package weather_aggregator.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import weather_aggregator.IntegrationTest;
import weather_aggregator.cache.GeocodingCache;
import weather_aggregator.cache.WeatherCache;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.redis.CacheJsonSerializer;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.DataOrigin;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@IntegrationTest
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("Интеграционное тестирование Cache Aside")
class WeatherCacheAsideIntegrationTest {

    private static final String CITY = "Berlin";

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final WeatherData FRESH_WEATHER =
            new WeatherData(
                    BERLIN,
                    5.2,
                    2.1,
                    78,
                    3.5,
                    WeatherSource.OPEN_METEO,
                    Instant.parse("2026-12-16T12:00:00Z")
            );

    private static final WeatherData STALE_WEATHER =
            new WeatherData(
                    BERLIN,
                    3.8,
                    0.9,
                    82,
                    4.1,
                    WeatherSource.OPEN_METEO,
                    Instant.parse("2026-12-16T10:00:00Z")
            );

    @Container
    static final GenericContainer<?> redis =
            new GenericContainer<>(
                    DockerImageName.parse("redis:7.4-alpine")
            ).withExposedPorts(6379);

    @DynamicPropertySource
    static void configureRedis(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "spring.data.redis.host",
                redis::getHost
        );

        registry.add(
                "spring.data.redis.port",
                () -> redis.getMappedPort(6379)
        );
    }

    @Autowired
    private WeatherService weatherService;

    @Autowired
    private WeatherCache weatherCache;

    @Autowired
    private GeocodingCache geocodingCache;

    @Autowired
    private CacheKeyFactory keyFactory;

    @Autowired
    private CacheJsonSerializer serializer;

    @Autowired
    private CacheProperties cacheProperties;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private Clock clock;

    @MockitoBean
    private WeatherProvider weatherProvider;

    @MockitoBean
    private GeocodingProvider geocodingProvider;

    @BeforeEach
    void clearCache() {

        redisTemplate.delete(
                List.of(
                        keyFactory.weather(BERLIN),
                        keyFactory.geocoding(CITY),
                        keyFactory.geocoding("Prague")
                )
        );
    }

    @Nested
    @DisplayName("Базовые сценарии Cache Aside")
    class CacheAsideTests {

        @Test
        @DisplayName("Получение и сохранение данных при холодном кэше")
        void shouldRetrieveAndCacheWeather() {

            when(geocodingProvider.search(CITY))
                    .thenReturn(List.of(BERLIN));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(result.cached()).isFalse();
            assertThat(result.stale()).isFalse();

            assertThat(geocodingCache.find(CITY))
                    .isPresent();

            assertThat(weatherCache.find(BERLIN))
                    .isPresent();

            assertThat(
                    geocodingCache.find(CITY)
                            .orElseThrow()
                            .data()
            ).containsExactly(BERLIN);

            assertThat(
                    weatherCache.find(BERLIN)
                            .orElseThrow()
                            .data()
            ).isEqualTo(FRESH_WEATHER);

            verify(geocodingProvider).search(CITY);
            verify(weatherProvider).getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Повторный запрос использует данные из Redis")
        void shouldUseCacheForRepeatedRequests() {

            when(geocodingProvider.search(CITY))
                    .thenReturn(List.of(BERLIN));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var first = weatherService.getWeatherData(CITY);

            var second = weatherService.getWeatherData(CITY);

            assertThat(first.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(second.origin())
                    .isEqualTo(DataOrigin.CACHE);

            assertThat(second.data())
                    .isEqualTo(first.data());

            assertThat(second.cached()).isTrue();
            assertThat(second.stale()).isFalse();

            verify(geocodingProvider, times(1))
                    .search(CITY);

            verify(weatherProvider, times(1))
                    .getWeatherData(BERLIN);

            verifyNoMoreInteractions(
                    geocodingProvider,
                    weatherProvider
            );
        }

        @Test
        @DisplayName("При наличии геокодирования вызывается только погодный API")
        void shouldUseCachedLocationAndRequestWeather() {

            geocodingCache.save(
                    CITY,
                    List.of(BERLIN)
            );

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            verifyNoInteractions(geocodingProvider);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Различное написание города использует существующий кэш")
        void shouldUseSameCacheForNormalizedCityNames() {

            when(geocodingProvider.search(CITY))
                    .thenReturn(List.of(BERLIN));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var first = weatherService.getWeatherData(CITY);

            var second =
                    weatherService.getWeatherData("  berlin  ");

            var third =
                    weatherService.getWeatherData("BERLIN");

            assertThat(first.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(second.origin())
                    .isEqualTo(DataOrigin.CACHE);

            assertThat(third.origin())
                    .isEqualTo(DataOrigin.CACHE);

            verify(geocodingProvider, times(1))
                    .search(CITY);

            verify(weatherProvider, times(1))
                    .getWeatherData(BERLIN);

            verifyNoMoreInteractions(
                    geocodingProvider,
                    weatherProvider
            );
        }
    }

    @Nested
    @DisplayName("Актуальность кэшированных данных")
    class CacheExpirationTests {

        @Test
        @DisplayName("Обновление погоды после истечения Soft TTL")
        void shouldRefreshStaleWeather() {

            geocodingCache.save(CITY, List.of(BERLIN));

            saveStaleWeather();

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER)
                    .isNotEqualTo(STALE_WEATHER);

            var updatedEntry = weatherCache.find(BERLIN)
                    .orElseThrow();

            assertThat(updatedEntry.data())
                    .isEqualTo(FRESH_WEATHER);

            verifyNoInteractions(geocodingProvider);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Проверка фактического Hard TTL в Redis")
        void shouldSetCorrectHardTtl() {

            geocodingCache.save(CITY, List.of(BERLIN));

            weatherCache.save(BERLIN, FRESH_WEATHER);

            Long weatherTtl = redisTemplate.getExpire(
                    keyFactory.weather(BERLIN),
                    TimeUnit.MILLISECONDS
            );

            Long geocodingTtl = redisTemplate.getExpire(
                    keyFactory.geocoding(CITY),
                    TimeUnit.MILLISECONDS
            );

            long expectedWeatherTtl =
                    cacheProperties.weather()
                            .hardTtl()
                            .toMillis();

            long expectedGeocodingTtl =
                    cacheProperties.geocoding()
                            .hardTtl()
                            .toMillis();

            assertThat(weatherTtl)
                    .isNotNull()
                    .isPositive()
                    .isBetween(
                            expectedWeatherTtl - 5000,
                            expectedWeatherTtl
                    );

            assertThat(geocodingTtl)
                    .isNotNull()
                    .isPositive()
                    .isBetween(
                            expectedGeocodingTtl - 5000,
                            expectedGeocodingTtl
                    );
        }
    }

    @Nested
    @DisplayName("Отказоустойчивость")
    class ResilienceTests {

        @Test
        @DisplayName("Возврат устаревшей погоды при отказе API")
        void shouldReturnStaleWeatherWhenProviderFails() {

            geocodingCache.save(CITY, List.of(BERLIN));

            saveStaleWeather();

            String key = keyFactory.weather(BERLIN);

            String originalJson =
                    redisTemplate.opsForValue().get(key);

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(new ProviderUnavailableException(
                            "Open-Meteo weather request failed"
                    ));

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(STALE_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.STALE_CACHE);

            assertThat(result.cached()).isTrue();
            assertThat(result.stale()).isTrue();

            assertThat(redisTemplate.opsForValue().get(key))
                    .isEqualTo(originalJson);

            verifyNoInteractions(geocodingProvider);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Использование устаревшей локации при отказе геокодирования")
        void shouldUseStaleLocationWhenGeocodingFails() {

            saveStaleGeocoding();

            when(geocodingProvider.search(CITY))
                    .thenThrow(new ProviderUnavailableException(
                            "Open-Meteo Geocoding request failed"
                    ));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            verify(geocodingProvider).search(CITY);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Запрет использования данных после Hard TTL")
        void shouldRejectExpiredWeatherWhenProviderFails() {

            geocodingCache.save(CITY, List.of(BERLIN));

            CacheEntry<WeatherData> expiredEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            clock.instant()
                                    .minus(
                                            cacheProperties.weather()
                                                    .hardTtl()
                                    )
                                    .minusSeconds(1)
                    );

            redisTemplate.opsForValue().set(
                    keyFactory.weather(BERLIN),
                    serializer.serialize(expiredEntry),
                    Duration.ofMinutes(5)
            );

            var exception = new ProviderUnavailableException(
                    "Open-Meteo weather request failed"
            );

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(CITY)
            ).isSameAs(exception);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }

        @Test
        @DisplayName("Восстановление поврежденной записи Redis")
        void shouldRecoverCorruptedWeatherEntry() {

            geocodingCache.save(CITY, List.of(BERLIN));

            String key = keyFactory.weather(BERLIN);

            redisTemplate.opsForValue().set(
                    key,
                    "{invalid-json",
                    Duration.ofMinutes(5)
            );

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(
                    weatherCache.find(BERLIN)
                            .orElseThrow()
                            .data()
            ).isEqualTo(FRESH_WEATHER);

            verify(weatherProvider)
                    .getWeatherData(BERLIN);
        }
    }

    @Nested
    @DisplayName("Обработка ошибок входных данных")
    class ValidationTests {

        @Test
        @DisplayName("Отсутствующий город не сохраняется в Redis")
        void shouldNotCacheUnknownCity() {

            String city = "Prague";

            when(geocodingProvider.search(city))
                    .thenReturn(List.of());

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(city)
            ).isExactlyInstanceOf(CityNotFoundException.class);

            assertThat(
                    redisTemplate.hasKey(
                            keyFactory.geocoding(city)
                    )
            ).isFalse();

            verify(geocodingProvider).search(city);

            verifyNoInteractions(weatherProvider);
        }

        @Test
        @DisplayName("Некорректный город отклоняется до обращения к API")
        void shouldRejectInvalidCity() {

            assertThatThrownBy(() ->
                    weatherService.getWeatherData("   ")
            ).isExactlyInstanceOf(InvalidCityException.class);

            verifyNoInteractions(
                    geocodingProvider,
                    weatherProvider
            );
        }
    }

    private void saveStaleWeather() {

        Duration age = cacheProperties.weather()
                .softTtl()
                .plusMinutes(1);

        CacheEntry<WeatherData> entry =
                new CacheEntry<>(
                        STALE_WEATHER,
                        clock.instant().minus(age)
                );

        redisTemplate.opsForValue().set(
                keyFactory.weather(BERLIN),
                serializer.serialize(entry),
                cacheProperties.weather()
                        .hardTtl()
                        .minus(age)
        );
    }

    private void saveStaleGeocoding() {

        Duration age = cacheProperties.geocoding()
                .softTtl()
                .plusMinutes(1);

        CacheEntry<List<Location>> entry =
                new CacheEntry<>(
                        List.of(BERLIN),
                        clock.instant().minus(age)
                );

        redisTemplate.opsForValue().set(
                keyFactory.geocoding(CITY),
                serializer.serialize(entry),
                cacheProperties.geocoding()
                        .hardTtl()
                        .minus(age)
        );
    }
}
