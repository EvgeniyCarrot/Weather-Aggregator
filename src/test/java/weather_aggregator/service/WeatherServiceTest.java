package weather_aggregator.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import weather_aggregator.cache.CacheAsideExecutor;
import weather_aggregator.cache.WeatherCache;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.DataOrigin;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Тестирование WeatherService")
class WeatherServiceTest {

    private static final String CITY = "Berlin";

    private static final Instant NOW =
            Instant.parse("2026-12-16T12:00:00Z");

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
                    NOW.minusSeconds(60)
            );

    private static final WeatherData STALE_WEATHER =
            new WeatherData(
                    BERLIN,
                    3.8,
                    0.9,
                    82,
                    4.1,
                    WeatherSource.OPEN_METEO,
                    NOW.minus(Duration.ofHours(2))
            );

    @Mock
    private GeocodingService geocodingService;

    @Mock
    private WeatherProvider weatherProvider;

    @Mock
    private WeatherCache weatherCache;

    private WeatherService weatherService;

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                NOW,
                ZoneOffset.UTC
        );

        CachePolicy weatherPolicy = new CachePolicy(
                Duration.ofMinutes(10),
                Duration.ofHours(24)
        );

        CachePolicy geocodingPolicy = new CachePolicy(
                Duration.ofHours(24),
                Duration.ofDays(7)
        );

        CacheProperties cacheProperties =
                new CacheProperties(
                        weatherPolicy,
                        geocodingPolicy
                );

        CacheAsideExecutor cacheAsideExecutor =
                new CacheAsideExecutor(clock);

        weatherService = new WeatherService(
                geocodingService,
                weatherProvider,
                weatherCache,
                cacheAsideExecutor,
                cacheProperties
        );
    }

    @Nested
    @DisplayName("Получение погодных данных")
    class WeatherRetrievalTests {

        @Test
        @DisplayName("Успешное получение погоды от провайдера")
        void shouldRetrieveWeatherForCity() {

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.empty());

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(result.cached()).isFalse();
            assertThat(result.stale()).isFalse();

            verify(geocodingService).resolveLocation(CITY);
            verify(weatherCache).find(BERLIN);
            verify(weatherProvider).getWeatherData(BERLIN);
            verify(weatherCache).save(BERLIN, FRESH_WEATHER);
        }

        @Test
        @DisplayName("Соблюдение последовательности получения погоды")
        void shouldResolveLocationBeforeRequestingWeather() {

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.empty());

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            weatherService.getWeatherData(CITY);

            InOrder order = inOrder(
                    geocodingService,
                    weatherCache,
                    weatherProvider
            );

            order.verify(geocodingService)
                    .resolveLocation(CITY);

            order.verify(weatherCache)
                    .find(BERLIN);

            order.verify(weatherProvider)
                    .getWeatherData(BERLIN);

            order.verify(weatherCache)
                    .save(BERLIN, FRESH_WEATHER);

            verifyNoMoreInteractions(
                    geocodingService,
                    weatherCache,
                    weatherProvider
            );
        }
    }

    @Nested
    @DisplayName("Работа с кэшем")
    class CacheTests {

        @Test
        @DisplayName("Получение актуальной погоды из кэша")
        void shouldReturnFreshCachedWeather() {

            CacheEntry<WeatherData> entry =
                    new CacheEntry<>(
                            FRESH_WEATHER,
                            NOW.minus(Duration.ofMinutes(1))
                    );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(entry));

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.CACHE);

            assertThat(result.cached()).isTrue();
            assertThat(result.stale()).isFalse();

            verify(geocodingService).resolveLocation(CITY);
            verify(weatherCache).find(BERLIN);

            verifyNoInteractions(weatherProvider);

            verify(weatherCache, never())
                    .save(any(), any());
        }

        @Test
        @DisplayName("Обновление устаревших данных через провайдера")
        void shouldRefreshStaleWeather() {

            CacheEntry<WeatherData> staleEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofHours(2))
                    );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(staleEntry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER)
                    .isNotEqualTo(STALE_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            assertThat(result.cached()).isFalse();
            assertThat(result.stale()).isFalse();

            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache).save(
                    BERLIN,
                    FRESH_WEATHER
            );

            verify(weatherCache, never())
                    .save(BERLIN, STALE_WEATHER);
        }

        @Test
        @DisplayName("Получение новых данных после истечения Hard TTL")
        void shouldRefreshExpiredWeather() {

            CacheEntry<WeatherData> expiredEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofHours(25))
                    );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(expiredEntry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache).save(
                    BERLIN,
                    FRESH_WEATHER
            );
        }

        @Test
        @DisplayName("Обновление погоды на границе Soft TTL")
        void shouldRefreshWeatherAtSoftTtl() {

            CacheEntry<WeatherData> entry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofMinutes(10))
                    );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(entry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenReturn(FRESH_WEATHER);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(FRESH_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.PROVIDER);

            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache).save(
                    BERLIN,
                    FRESH_WEATHER
            );
        }
    }

    @Nested
    @DisplayName("Обработка ошибок геокодирования")
    class GeocodingFailureTests {

        @Test
        @DisplayName("Отсутствие запроса погоды для ненайденного города")
        void shouldNotRequestWeatherWhenCityNotFound() {

            String city = "Saint-Petersburg";

            var exception = new CityNotFoundException(city);

            when(geocodingService.resolveLocation(city))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(city)
            ).isSameAs(exception);

            verify(geocodingService).resolveLocation(city);

            verifyNoInteractions(
                    weatherProvider,
                    weatherCache
            );
        }

        @Test
        @DisplayName("Отсутствие запроса погоды при ошибке геокодирования")
        void shouldNotRequestWeatherWhenGeocodingFailed() {

            String city = "Paris";

            var exception = new ProviderUnavailableException(
                    "Open-Meteo Geocoding request failed"
            );

            when(geocodingService.resolveLocation(city))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(city)
            ).isSameAs(exception);

            verify(geocodingService).resolveLocation(city);

            verifyNoInteractions(
                    weatherProvider,
                    weatherCache
            );
        }

        @Test
        @DisplayName("Отклонение некорректного названия города")
        void shouldNotRequestWeatherForInvalidCity() {

            String city = " ";

            var exception = new InvalidCityException();

            when(geocodingService.resolveLocation(city))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(city)
            ).isSameAs(exception);

            verify(geocodingService).resolveLocation(city);

            verifyNoInteractions(
                    weatherProvider,
                    weatherCache
            );
        }
    }

    @Nested
    @DisplayName("Отказоустойчивость")
    class ResilienceTests {

        @Test
        @DisplayName("Передача ошибки провайдера при отсутствии кэша")
        void shouldPropagateWeatherProviderException() {

            var exception = new ProviderUnavailableException(
                    "Open-Meteo weather request failed"
            );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.empty());

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(CITY)
            ).isSameAs(exception);

            verify(geocodingService).resolveLocation(CITY);
            verify(weatherCache).find(BERLIN);
            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache, never())
                    .save(any(), any());
        }

        @Test
        @DisplayName("Возврат устаревшей погоды при недоступности API")
        void shouldReturnStaleWeatherWhenProviderFails() {

            CacheEntry<WeatherData> staleEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofHours(2))
                    );

            var exception = new ProviderUnavailableException(
                    "Open-Meteo weather request failed"
            );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(staleEntry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(exception);

            var result = weatherService.getWeatherData(CITY);

            assertThat(result.data())
                    .isEqualTo(STALE_WEATHER);

            assertThat(result.origin())
                    .isEqualTo(DataOrigin.STALE_CACHE);

            assertThat(result.cached()).isTrue();
            assertThat(result.stale()).isTrue();

            assertThat(result.data().weatherSource())
                    .isEqualTo(WeatherSource.OPEN_METEO);

            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache, never())
                    .save(any(), any());
        }

        @Test
        @DisplayName("Запрет возврата погоды после истечения Hard TTL")
        void shouldRejectExpiredWeatherWhenProviderFails() {

            CacheEntry<WeatherData> expiredEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofHours(25))
                    );

            var exception = new ProviderUnavailableException(
                    "Open-Meteo weather request failed"
            );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(expiredEntry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(CITY)
            ).isSameAs(exception);

            verify(weatherProvider).getWeatherData(BERLIN);

            verify(weatherCache, never())
                    .save(any(), any());
        }

        @Test
        @DisplayName("Непредвиденная ошибка провайдера не скрывается кэшем")
        void shouldPropagateUnexpectedProviderException() {

            CacheEntry<WeatherData> staleEntry =
                    new CacheEntry<>(
                            STALE_WEATHER,
                            NOW.minus(Duration.ofHours(2))
                    );

            var exception = new IllegalStateException(
                    "Unexpected provider error"
            );

            when(geocodingService.resolveLocation(CITY))
                    .thenReturn(BERLIN);

            when(weatherCache.find(BERLIN))
                    .thenReturn(Optional.of(staleEntry));

            when(weatherProvider.getWeatherData(BERLIN))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    weatherService.getWeatherData(CITY)
            ).isSameAs(exception);

            verify(weatherCache, never())
                    .save(any(), any());
        }
    }
}
