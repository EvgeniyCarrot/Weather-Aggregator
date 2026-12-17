package weather_aggregator.service;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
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
import weather_aggregator.integration.resilience.WeatherCircuitBreakers;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.HALF_OPEN;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.springframework.test.web.client.ExpectedCount.times;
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
        "app.circuit-breaker.sliding-window-size=10",
        "app.circuit-breaker.minimum-number-of-calls=5",
        "app.circuit-breaker.failure-rate-threshold=50",
        "app.circuit-breaker.wait-duration-in-open-state=3s",
        "app.circuit-breaker.permitted-number-of-calls-in-half-open-state=3",
        "spring.data.redis.database=0"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Testcontainers
@Execution(ExecutionMode.SAME_THREAD)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WeatherCircuitBreakerIntegrationTest {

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

    @Autowired private WeatherCircuitBreakers breakers;

    private CircuitBreaker meteo;
    private CircuitBreaker backup;
    private String key;

    @BeforeEach
    void prepare() throws Exception {
        meteo = breakers.forProvider(WeatherSource.OPEN_METEO);
        backup = breakers.forProvider(WeatherSource.OPEN_WEATHER);
        meteo.reset();
        backup.reset();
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
    @DisplayName("Пять отказов открывают Open-Meteo. Шестой запрос идет только в OpenWeather")
    void skipsBlockedPrimaryThenUsesRedis() throws Exception {
        primary.expect(times(5), method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        expectBackupSuccess(6);

        for (int i = 0; i < 5; i++) {
            assertThat(meteo.getState()).isEqualTo(CLOSED);
            redis.delete(key);
            expectWeather("OPEN_WEATHER", 5.5, "PROVIDER", false, false);
        }
        assertThat(meteo.getState()).isEqualTo(OPEN);

        redis.delete(key);
        expectWeather("OPEN_WEATHER", 5.5, "PROVIDER", false, false);
        assertThat(meteo.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
        assertThat(backup.getState()).isEqualTo(CLOSED);
        assertThat(backup.getMetrics().getNumberOfSuccessfulCalls()).isEqualTo(6);
        assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isPositive();
        expectWeather("OPEN_WEATHER", 5.5, "CACHE", true, false);
        assertThat(meteo.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
        assertThat(backup.getMetrics().getNumberOfSuccessfulCalls()).isEqualTo(6);
        verifyRequests();
    }

    @Test
    @DisplayName("После пяти двойных отказов оба API блокируются. Без кэша возвращается 503")
    void returns503WithoutHttpWhenBothAreOpen() throws Exception {
        primary.expect(times(5), method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        fallback.expect(times(5), method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        for (int i = 0; i < 5; i++) {
            request().andExpect(status().isServiceUnavailable());
        }
        assertThat(meteo.getState()).isEqualTo(OPEN);
        assertThat(backup.getState()).isEqualTo(OPEN);
        request().andExpect(status().isServiceUnavailable());
        assertThat(redis.hasKey(key)).isFalse();
        assertBothRejectedOnce();
        verifyRequests();
    }

    @Test
    @DisplayName("При двух блокировках устаревшие данные возвращаются без продления TTL")
    void servesStaleWithoutRefreshingWhenBothAreOpen() throws Exception {
        var cachedAt = clock.instant().minus(Duration.ofMinutes(15));
        var weather = new WeatherData(BERLIN, 1.5, 0.1, 84, 2.0,
                WeatherSource.OPEN_WEATHER, cachedAt);
        var original = serializer.serialize(new CacheEntry<>(weather, cachedAt));
        redis.opsForValue().set(key, original, Duration.ofMinutes(5));
        Long before = redis.getExpire(key, TimeUnit.MILLISECONDS);
        assertThat(before).isPositive();

        meteo.transitionToOpenState();
        backup.transitionToOpenState();
        expectWeather("OPEN_WEATHER", 1.5, "STALE_CACHE", true, true);
        assertBothRejectedOnce();
        assertThat(redis.opsForValue().get(key)).isEqualTo(original);
        assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS))
                .isPositive().isLessThanOrEqualTo(before);
        verifyRequests();
    }

    @Test
    @DisplayName("После паузы свежий кэш сохраняет OPEN, три промаха восстанавливают Open-Meteo")
    void recoversOnThreeRealServiceCallsAfterWait() throws Exception {
        expectBackupSuccess(1);
        primary.expect(times(3), method(HttpMethod.GET)).andRespond(withSuccess("""
                {"current":{"time":1797163200,"temperature_2m":6.2,
                  "apparent_temperature":3.1,"relative_humidity_2m":73,"wind_speed_10m":2.5}}
                """, MediaType.APPLICATION_JSON));
        meteo.transitionToOpenState();
        expectWeather("OPEN_WEATHER", 5.5, "PROVIDER", false, false);
        assertThat(meteo.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);

        Thread.sleep(Duration.ofMillis(3200));
        expectWeather("OPEN_WEATHER", 5.5, "CACHE", true, false);
        assertThat(meteo.getState()).isEqualTo(OPEN);

        for (int probe = 1; probe <= 3; probe++) {
            redis.delete(key);
            expectWeather("OPEN_METEO", 6.2, "PROVIDER", false, false);
            assertThat(meteo.getState()).as("Проба %d", probe)
                    .isEqualTo(probe < 3 ? HALF_OPEN : CLOSED);
        }

        expectWeather("OPEN_METEO", 6.2, "CACHE", true, false);
        assertThat(backup.getMetrics().getNumberOfSuccessfulCalls()).isEqualTo(1);
        verifyRequests();
    }

    private void assertBothRejectedOnce() {
        assertThat(meteo.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
        assertThat(backup.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
    }

    private void expectBackupSuccess(int count) {
        fallback.expect(times(count), method(HttpMethod.GET)).andRespond(withSuccess("""
                {"main":{"temp":5.5,"feels_like":2.4,"humidity":80},
                 "wind":{"speed":3.8},"dt":1797163200}
                """, MediaType.APPLICATION_JSON));
    }

    private void verifyRequests() {
        primary.verify();
        fallback.verify();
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
