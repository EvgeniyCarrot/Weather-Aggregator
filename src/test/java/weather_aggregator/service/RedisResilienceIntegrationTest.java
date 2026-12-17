package weather_aggregator.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.cache.redis.RedisCacheStorage;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.data.redis.connect-timeout=1s",
        "spring.data.redis.timeout=500ms",
        "spring.data.redis.database=0"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Testcontainers
@Execution(ExecutionMode.SAME_THREAD)
@DirtiesContext(
        classMode = DirtiesContext.ClassMode.AFTER_CLASS
)
@EnabledIfEnvironmentVariable(
        named = "RUN_REDIS_RESILIENCE_TESTS",
        matches = "true"
)
public class RedisResilienceIntegrationTest {

    private static final String CITY = "Berlin";

    private static final String URL = "/api/v1/weather";

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final WeatherData WEATHER =
            new WeatherData(
                    BERLIN,
                    5.2,
                    2.1,
                    78,
                    3.5,
                    WeatherSource.OPEN_METEO,
                    Instant.parse("2026-12-15T08:00:00Z")
            );

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(
                    DockerImageName.parse("redis:7.4-alpine")
            ).withExposedPorts(6379);

    @DynamicPropertySource
    static void configureRedis(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "spring.data.redis.host",
                REDIS::getHost
        );

        registry.add(
                "spring.data.redis.port",
                () -> REDIS.getMappedPort(6379)
        );
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private RedisCacheStorage storage;

    @Autowired
    private CacheKeyFactory keys;

    @MockitoBean
    private GeocodingProvider geocoding;

    @MockitoBean
    private WeatherProvider weather;

    @BeforeEach
    void verifyContainerAndClearTestKeys() throws Exception {

        String marker = "test:marker:" + UUID.randomUUID();

        var reply = REDIS.execInContainer(
                "redis-cli",
                "SET",
                marker,
                "ok",
                "EX",
                "60"
        );

        assertThat(reply.getStdout().trim())
                .isEqualTo("OK");

        assertThat(redis.opsForValue().get(marker))
                .as("Spring должен подключиться к Redis из Testcontainers")
                .isEqualTo("ok");

        redis.delete(
                List.of(
                        marker,
                        keys.geocoding(CITY),
                        keys.weather(BERLIN)
                )
        );
    }

    @Test
    @DisplayName("Redis удаляет запись по истечении Hard TTL")
    void shouldExpireKeyInRedis() {

        String key = "test:ttl:" + UUID.randomUUID();

        CachePolicy policy = new CachePolicy(
                Duration.ofSeconds(1),
                Duration.ofSeconds(4)
        );

        storage.save(key, WEATHER, policy);

        assertThat(redis.opsForValue().get(key))
                .isNotNull();

        assertThat(redis.getExpire(
                key,
                TimeUnit.MILLISECONDS
        )).isBetween(1L, 4000L);

        await()
                .pollInterval(Duration.ofMillis(100))
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> {

                    assertThat(redis.getExpire(
                            key,
                            TimeUnit.SECONDS
                    )).isEqualTo(-2L);

                    assertThat(redis.opsForValue().get(key))
                            .isNull();
                });
    }

    @Test
    @DisplayName("Таймаут Redis не мешает вернуть данные поставщика")
    void shouldFailOpen() throws Exception {

        stubProviders();

        duringOutage(() ->
                expectWeather("PROVIDER", false)
        );

        verify(geocoding).search(CITY);

        verify(weather).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Восстановление кэширования без перезапуска приложения")
    void shouldRecoverWithoutRestart() throws Exception {

        stubProviders();

        expectWeather("PROVIDER", false);

        expectWeather("CACHE", true);

        duringOutage(() ->
                expectWeather("PROVIDER", false)
        );

        redis.delete(
                List.of(
                        keys.geocoding(CITY),
                        keys.weather(BERLIN)
                )
        );

        clearInvocations(geocoding, weather);

        expectWeather("PROVIDER", false);

        assertThat(redis.hasKey(keys.geocoding(CITY)))
                .isTrue();

        assertThat(redis.hasKey(keys.weather(BERLIN)))
                .isTrue();

        expectWeather("CACHE", true);

        verify(geocoding).search(CITY);

        verify(weather).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Redis и погодный провайдер недоступны")
    void shouldReturn503WhenWeatherAndRedisFail()
            throws Exception {

        when(geocoding.search(CITY))
                .thenReturn(List.of(BERLIN));

        when(weather.getWeatherSource())
                .thenReturn(WeatherSource.OPEN_METEO);

        when(weather.getWeatherData(BERLIN))
                .thenThrow(
                        new WeatherProviderException(
                                WeatherSource.OPEN_METEO,
                                ProviderFailureType.TIMEOUT,
                                "Open-Meteo request timed out"
                        )
                );

        duringOutage(this::expectUnavailable);

        verify(geocoding).search(CITY);

        verify(weather).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Redis и геокодирование недоступны")
    void shouldReturn503WhenGeocodingAndRedisFail()
            throws Exception {

        when(geocoding.search(CITY))
                .thenThrow(
                        new ProviderUnavailableException(
                                "Geocoding timeout"
                        )
                );

        duringOutage(this::expectUnavailable);

        verify(geocoding).search(CITY);

        verifyNoInteractions(weather);
    }

    private void stubProviders() {

        when(geocoding.search(CITY))
                .thenReturn(List.of(BERLIN));

        when(weather.getWeatherSource())
                .thenReturn(WeatherSource.OPEN_METEO);

        when(weather.getWeatherData(BERLIN))
                .thenReturn(WEATHER);
    }

    private void expectWeather(
            String origin,
            boolean cached
    ) throws Exception {

        mvc.perform(
                        get(URL)
                                .param("city", CITY)
                                .accept(MediaType.APPLICATION_JSON)
                )
                .andExpect(status().isOk())

                .andExpect(jsonPath("$.city")
                        .value(CITY))

                .andExpect(jsonPath("$.temperature")
                        .value(5.2))

                .andExpect(jsonPath("$.provider")
                        .value("OPEN_METEO"))

                .andExpect(jsonPath("$.cache.origin")
                        .value(origin))

                .andExpect(jsonPath("$.cache.cached")
                        .value(cached))

                .andExpect(jsonPath("$.cache.stale")
                        .value(false));
    }

    private void expectUnavailable() throws Exception {

        mvc.perform(
                        get(URL)
                                .param("city", CITY)
                                .accept(
                                        MediaType.APPLICATION_JSON,
                                        MediaType.APPLICATION_PROBLEM_JSON
                                )
                )
                .andExpect(status().isServiceUnavailable())

                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))

                .andExpect(jsonPath("$.status")
                        .value(503))

                .andExpect(jsonPath("$.errorCode")
                        .value("PROVIDER_UNAVAILABLE"))

                .andExpect(jsonPath("$.cache")
                        .doesNotHaveJsonPath());
    }

    private void duringOutage(
            CheckedAction action
    ) throws Exception {

        var docker = DockerClientFactory
                .instance()
                .client();

        String id = REDIS.getContainerId();

        docker.pauseContainerCmd(id).exec();

        try {

            assertThatThrownBy(() ->
                    redis.hasKey(keys.weather(BERLIN))
            ).isInstanceOf(DataAccessException.class);

            action.run();

        } finally {

            docker.unpauseContainerCmd(id).exec();
        }

        await()
                .atMost(Duration.ofSeconds(15))
                .until(() -> {

                    try {

                        return redis.hasKey(
                                keys.weather(BERLIN)
                        ) != null;

                    } catch (DataAccessException e) {

                        return false;
                    }
                });
    }

    @FunctionalInterface
    private interface CheckedAction {

        void run() throws Exception;
    }
}