package weather_aggregator.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.integration.openweather.OpenWeatherClient;
import weather_aggregator.model.Location;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RUN_OPENWEATHER_LIVE_TESTS", matches = "true")
@SpringBootTest(properties = {
        "app.openweather.enabled=true",
        "app.openweather.base-url=https://api.openweathermap.org",
        "app.openweather.api-key=${OPENWEATHER_API_KEY:}",
        "app.openweather.connect-timeout=5s",
        "app.openweather.read-timeout=10s",
        "app.cache.weather.soft-ttl=10m",
        "app.cache.weather.hard-ttl=24h",
        "spring.data.redis.database=0"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OpenWeatherFallbackLiveTest {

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

    @TestBean(name = "openMeteoWeatherRestClient", methodName = "primaryClient",
            enforceOverride = true)
    private RestClient meteoClient;

    static RestClient primaryClient() {
        var builder = RestClient.builder().baseUrl("https://api.open-meteo.com");
        primary = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    @MockitoBean private GeocodingProvider geocoding;
    @MockitoSpyBean private OpenWeatherClient openWeather;
    @Autowired private MockMvc mvc;
    @Autowired private StringRedisTemplate redis;
    @Autowired private CacheKeyFactory keys;
    @Autowired private JsonMapper json;

    @Test
    @DisplayName("После HTTP 503 один запрос к OpenWeather обслуживает два обращения к REST API")
    void shouldCacheRealFallbackResponse() throws Exception {
        String marker = "test:marker:" + UUID.randomUUID();
        var reply = REDIS.execInContainer("redis-cli", "SET", marker, "ok", "EX", "60");
        assertThat(reply.getStdout().trim()).isEqualTo("OK");
        assertThat(redis.opsForValue().get(marker)).isEqualTo("ok");

        String key = keys.weather(BERLIN);
        assertThat(redis.hasKey(key)).isFalse();
        when(geocoding.search(BERLIN.city())).thenReturn(List.of(BERLIN));
        primary.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        var first = request("PROVIDER", false).andReturn().getResponse();
        primary.verify();
        verify(openWeather).getWeatherData(BERLIN);
        assertThat(redis.getExpire(key)).isPositive();

        // Повторное обращение к Open-Meteo приведет к ошибке MockRestServiceServer.
        primary.reset();
        var second = request("CACHE", true).andReturn().getResponse();
        primary.verify();
        // verify без times проверяет ровно один вызов за весь тест.
        verify(openWeather).getWeatherData(any());

        var fresh = json.readTree(first.getContentAsByteArray());
        var cached = json.readTree(second.getContentAsByteArray());
        for (String field : List.of("city", "country", "provider", "observedAt",
                "temperature", "feelsLike", "humidity", "windSpeed")) {
            assertThat(fresh.hasNonNull(field)).as(field).isTrue();
            assertThat(cached.get(field)).as(field).isEqualTo(fresh.get(field));
        }
    }

    private ResultActions request(String origin, boolean cached) throws Exception {
        return mvc.perform(get("/api/v1/weather")
                        .param("city", BERLIN.city())
                        .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value(BERLIN.city()))
                .andExpect(jsonPath("$.provider").value("OPEN_WEATHER"))
                .andExpect(jsonPath("$.cache.origin").value(origin))
                .andExpect(jsonPath("$.cache.cached").value(cached))
                .andExpect(jsonPath("$.cache.stale").value(false));
    }
}