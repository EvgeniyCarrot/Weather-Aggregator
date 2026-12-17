package weather_aggregator.service;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.redis.CacheJsonSerializer;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.openweather.enabled=true",
        "app.openweather.base-url=https://api.openweathermap.org",
        "app.openweather.api-key=test-api-key",
        "app.openweather.connect-timeout=2s",
        "app.openweather.read-timeout=3s",
        "app.cache.weather.soft-ttl=10m",
        "app.cache.weather.hard-ttl=24h",
        "spring.data.redis.database=0"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Testcontainers
@Execution(ExecutionMode.SAME_THREAD)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WeatherFallbackCacheIntegrationTest {

    private static final Location BERLIN =
            new Location("Berlin", "Germany", 52.52437, 13.41053);

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.4-alpine")
    ).withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    private static MockRestServiceServer primary;
    private static MockRestServiceServer fallback;

    @TestBean(name = "openMeteoWeatherRestClient", methodName = "primaryClient",
            enforceOverride = true)
    private RestClient meteoClient;

    @TestBean(name = "openWeatherRestClient", methodName = "fallbackClient",
            enforceOverride = true)
    private RestClient weatherClient;

    static RestClient primaryClient() {
        var builder = RestClient.builder().baseUrl("https://api.open-meteo.com");
        primary = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    static RestClient fallbackClient() {
        var builder = RestClient.builder().baseUrl("https://api.openweathermap.org");
        fallback = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    @MockitoBean private GeocodingProvider geocoding;
    @Autowired private MockMvc mvc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private CacheKeyFactory keys;
    @Autowired private CacheJsonSerializer serializer;
    @Autowired private Clock clock;
    @Autowired
    private CircuitBreakerRegistry registry;

    private String key;

    @BeforeEach
    void prepare() throws Exception {
        registry.getAllCircuitBreakers()
                .forEach(CircuitBreaker::reset);

        primary.reset();
        fallback.reset();

        String marker = "test:marker:" + UUID.randomUUID();
        var reply = REDIS.execInContainer("redis-cli", "SET", marker, "ok", "EX", "60");
        assertThat(reply.getStdout().trim()).isEqualTo("OK");
        assertThat(redis.opsForValue().get(marker)).isEqualTo("ok");

        key = keys.weather(BERLIN);
        redis.delete(List.of(marker, key, keys.geocoding(BERLIN.city())));
        when(geocoding.search(BERLIN.city())).thenReturn(List.of(BERLIN));
    }

    @Test
    @DisplayName("При отказе Open-Meteo сохраняем ответ OpenWeather и читаем его из Redis")
    void cachesFallbackResponse() throws Exception {
        expectFallbackSuccess();
        expectWeather("OPEN_WEATHER", 5.5, "PROVIDER", false, false);
        assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isPositive();
        expectCacheHitWithoutHttp("OPEN_WEATHER", 5.5);
    }

    @Test
    @DisplayName("Ответ OpenWeather имеет приоритет над устаревшей записью Open-Meteo")
    void fallbackReplacesStaleEntry() throws Exception {
        seed(Duration.ofMinutes(15), WeatherSource.OPEN_METEO);
        expectFallbackSuccess();
        expectWeather("OPEN_WEATHER", 5.5, "PROVIDER", false, false);
        expectCacheHitWithoutHttp("OPEN_WEATHER", 5.5);
    }

    @Test
    @DisplayName("После Soft TTL основной поставщик снова может заменить данные OpenWeather")
    void primaryRecoversAfterSoftTtl() throws Exception {
        seed(Duration.ofMinutes(15), WeatherSource.OPEN_WEATHER);
        primary.expect(method(HttpMethod.GET)).andRespond(withSuccess("""
                {"current":{"time":1797163200,"temperature_2m":6.2,
                  "apparent_temperature":3.1,"relative_humidity_2m":73,"wind_speed_10m":2.5}}
                """, MediaType.APPLICATION_JSON));
        expectWeather("OPEN_METEO", 6.2, "PROVIDER", false, false);
        expectCacheHitWithoutHttp("OPEN_METEO", 6.2);
    }

    @Test
    @DisplayName("При двух отказах возвращаем STALE_CACHE без продления срока хранения")
    void bothFailWithStaleEntry() throws Exception {
        String raw = seed(Duration.ofMinutes(15), WeatherSource.OPEN_WEATHER);
        Long before = redis.getExpire(key, TimeUnit.MILLISECONDS);
        assertThat(before).isPositive();
        expectBothFailures();
        expectWeather("OPEN_WEATHER", 1.5, "STALE_CACHE", true, true);
        verifyRequests();
        assertThat(redis.opsForValue().get(key)).isEqualTo(raw);
        assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS))
                .isPositive().isLessThanOrEqualTo(before);
    }

    @Test
    @DisplayName("При двух отказах без записи возвращаем 503 и не кэшируем ошибку")
    void bothFailWithoutCache() throws Exception {
        expectBothFailures();
        request().andExpect(status().isServiceUnavailable());
        verifyRequests();
        assertThat(redis.hasKey(key)).isFalse();
    }

    @Test
    @DisplayName("Запись старше Hard TTL не используется даже при наличии ключа")
    void expiredEntryCannotRescueRequest() throws Exception {
        seed(Duration.ofHours(25), WeatherSource.OPEN_METEO);
        expectBothFailures();
        request().andExpect(status().isServiceUnavailable());
        verifyRequests();
    }

    private String seed(Duration age, WeatherSource source) {
        var cachedAt = clock.instant().minus(age);
        var data = new WeatherData(BERLIN, 1.5, 0.1, 84, 2.0, source, cachedAt);
        String raw = serializer.serialize(new CacheEntry<>(data, cachedAt));
        redis.opsForValue().set(key, raw, Duration.ofMinutes(5));
        return raw;
    }

    private void expectFallbackSuccess() {
        primary.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        fallback.expect(method(HttpMethod.GET)).andRespond(withSuccess("""
                {"main":{"temp":5.5,"feels_like":2.4,"humidity":80},
                 "wind":{"speed":3.8},"dt":1797163200}
                """, MediaType.APPLICATION_JSON));
    }

    private void expectBothFailures() {
        primary.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        fallback.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
    }

    private void verifyRequests() {
        primary.verify();
        fallback.verify();
    }

    private void expectCacheHitWithoutHttp(String provider, double temperature) throws Exception {
        verifyRequests();
        primary.reset();
        fallback.reset();
        expectWeather(provider, temperature, "CACHE", true, false);
        verifyRequests();
    }

    private ResultActions request() throws Exception {
        return mvc.perform(get("/api/v1/weather")
                .param("city", BERLIN.city())
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON));
    }

    private void expectWeather(String provider, double temperature, String origin,
                               boolean cached, boolean stale) throws Exception {
        request().andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value(BERLIN.city()))
                .andExpect(jsonPath("$.provider").value(provider))
                .andExpect(jsonPath("$.temperature").value(temperature))
                .andExpect(jsonPath("$.cache.origin").value(origin))
                .andExpect(jsonPath("$.cache.cached").value(cached))
                .andExpect(jsonPath("$.cache.stale").value(stale));
    }
}
