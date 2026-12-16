package weather_aggregator.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import weather_aggregator.cache.CacheAsideExecutor;
import weather_aggregator.cache.GeocodingCache;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.validation.CityNameRules;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Тестирование GeocodingService")
class GeocodingServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-12-16T12:00:00Z");

    private static final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    private static final Location BERN = new Location(
            "Bern",
            "Switzerland",
            46.94809,
            7.44744
    );

    @Mock
    private GeocodingProvider geocodingProvider;

    @Mock
    private GeocodingCache geocodingCache;

    private GeocodingService geocodingService;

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

        geocodingService = new GeocodingService(
                geocodingProvider,
                geocodingCache,
                cacheAsideExecutor,
                cacheProperties
        );
    }

    @Nested
    @DisplayName("Валидация входных данных")
    class ValidationTests {

        static Stream<String> invalidCityNames() {

            return Stream.of(
                    null,
                    "",
                    "   ",
                    "A",
                    "A".repeat(101)
            );
        }

        @ParameterizedTest
        @MethodSource("invalidCityNames")
        @DisplayName("Отклонение некорректного названия города")
        void shouldRejectInvalidCityNames(String city) {

            assertThatThrownBy(() ->
                    geocodingService.resolveLocation(city)
            )
                    .isExactlyInstanceOf(InvalidCityException.class)
                    .hasMessage(CityNameRules.ERROR_MESSAGE);

            verifyNoInteractions(
                    geocodingProvider,
                    geocodingCache
            );
        }

        @Test
        @DisplayName("Нормализация названия перед обращением к кэшу и API")
        void shouldNormalizeCity() {

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Berlin"))
                    .thenReturn(List.of(BERLIN));

            Location location =
                    geocodingService.resolveLocation(" Berlin ");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingCache).find("Berlin");

            verify(geocodingProvider).search("Berlin");

            verify(geocodingCache).save(
                    "Berlin",
                    List.of(BERLIN)
            );
        }
    }

    @Nested
    @DisplayName("Поиск и выбор города")
    class LocationResolutionTests {

        @Test
        @DisplayName("Успешное получение города")
        void shouldResolveLocation() {

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Berlin"))
                    .thenReturn(List.of(BERLIN));

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingProvider).search("Berlin");
        }

        @Test
        @DisplayName("Приоритет точного совпадения названия")
        void shouldPreferExactCityName() {

            when(geocodingCache.find("berlin"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("berlin"))
                    .thenReturn(List.of(BERN, BERLIN));

            Location location =
                    geocodingService.resolveLocation("berlin");

            assertThat(location).isEqualTo(BERLIN);
        }

        @Test
        @DisplayName("Выбор первого результата при отсутствии точного совпадения")
        void shouldReturnFirstResultWhenNoExactMatch() {

            when(geocodingCache.find("Ber"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Ber"))
                    .thenReturn(List.of(BERLIN, BERN));

            Location location =
                    geocodingService.resolveLocation("Ber");

            assertThat(location).isEqualTo(BERLIN);
        }

        @Test
        @DisplayName("Поиск точного совпадения без учета регистра")
        void shouldPreferExactMatchIgnoringCase() {

            when(geocodingCache.find("bErLiN"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("bErLiN"))
                    .thenReturn(List.of(BERN, BERLIN));

            Location location =
                    geocodingService.resolveLocation("bErLiN");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingProvider).search("bErLiN");
        }

        @Test
        @DisplayName("Исключение при отсутствии города")
        void shouldThrowWhenCityIsNotFound() {

            when(geocodingCache.find("Prague"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Prague"))
                    .thenReturn(List.of());

            assertThatThrownBy(() ->
                    geocodingService.resolveLocation("Prague")
            )
                    .isExactlyInstanceOf(CityNotFoundException.class)
                    .hasMessage("City 'Prague' was not found");
        }
    }

    @Nested
    @DisplayName("Работа с кэшем")
    class CacheTests {

        @Test
        @DisplayName("Получение актуальных данных без обращения к API")
        void shouldReturnFreshCachedLocation() {

            CacheEntry<List<Location>> entry =
                    new CacheEntry<>(
                            List.of(BERLIN),
                            NOW.minus(Duration.ofHours(1))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(entry));

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingCache).find("Berlin");

            verifyNoInteractions(geocodingProvider);

            verify(geocodingCache, never())
                    .save(anyString(), anyList());
        }

        @Test
        @DisplayName("Сохранение результата при отсутствии данных в кэше")
        void shouldSaveLocationsWhenCacheMiss() {

            List<Location> locations =
                    List.of(BERN, BERLIN);

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Berlin"))
                    .thenReturn(locations);

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingCache).find("Berlin");

            verify(geocodingProvider).search("Berlin");

            verify(geocodingCache).save(
                    "Berlin",
                    locations
            );
        }

        @Test
        @DisplayName("Обновление устаревших данных через API")
        void shouldRefreshStaleLocations() {

            CacheEntry<List<Location>> staleEntry =
                    new CacheEntry<>(
                            List.of(BERN),
                            NOW.minus(Duration.ofDays(2))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(staleEntry));

            when(geocodingProvider.search("Berlin"))
                    .thenReturn(List.of(BERLIN));

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingProvider).search("Berlin");

            verify(geocodingCache).save(
                    "Berlin",
                    List.of(BERLIN)
            );
        }

        @Test
        @DisplayName("Выбор точного совпадения среди кэшированных локаций")
        void shouldPreferExactMatchFromCache() {

            CacheEntry<List<Location>> entry =
                    new CacheEntry<>(
                            List.of(BERN, BERLIN),
                            NOW.minus(Duration.ofHours(1))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(entry));

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verifyNoInteractions(geocodingProvider);
        }
    }

    @Nested
    @DisplayName("Отказоустойчивость")
    class ResilienceTests {

        @Test
        @DisplayName("Передача ошибки провайдера при отсутствии кэша")
        void shouldPropagateProviderUnavailableException() {

            var exception = new ProviderUnavailableException(
                    "Open-Meteo Geocoding request failed"
            );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.empty());

            when(geocodingProvider.search("Berlin"))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    geocodingService.resolveLocation("Berlin")
            )
                    .isExactlyInstanceOf(
                            ProviderUnavailableException.class
                    )
                    .isSameAs(exception);

            verify(geocodingCache, never())
                    .save(anyString(), anyList());
        }

        @Test
        @DisplayName("Возврат устаревших данных при недоступности API")
        void shouldReturnStaleLocationWhenProviderFails() {

            CacheEntry<List<Location>> staleEntry =
                    new CacheEntry<>(
                            List.of(BERLIN),
                            NOW.minus(Duration.ofDays(2))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(staleEntry));

            when(geocodingProvider.search("Berlin"))
                    .thenThrow(new ProviderUnavailableException(
                            "Provider unavailable"
                    ));

            Location location =
                    geocodingService.resolveLocation("Berlin");

            assertThat(location).isEqualTo(BERLIN);

            verify(geocodingProvider).search("Berlin");

            verify(geocodingCache, never())
                    .save(anyString(), anyList());
        }

        @Test
        @DisplayName("Запрет использования данных после Hard TTL")
        void shouldRejectExpiredLocationWhenProviderFails() {

            CacheEntry<List<Location>> expiredEntry =
                    new CacheEntry<>(
                            List.of(BERLIN),
                            NOW.minus(Duration.ofDays(8))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(expiredEntry));

            var exception = new ProviderUnavailableException(
                    "Provider unavailable"
            );

            when(geocodingProvider.search("Berlin"))
                    .thenThrow(exception);

            assertThatThrownBy(() ->
                    geocodingService.resolveLocation("Berlin")
            ).isSameAs(exception);

            verify(geocodingCache, never())
                    .save(anyString(), anyList());
        }

        @Test
        @DisplayName("Устаревшая запись не скрывает отсутствие города")
        void shouldThrowCityNotFoundWhenProviderReturnsEmptyList() {

            CacheEntry<List<Location>> staleEntry =
                    new CacheEntry<>(
                            List.of(BERLIN),
                            NOW.minus(Duration.ofDays(2))
                    );

            when(geocodingCache.find("Berlin"))
                    .thenReturn(Optional.of(staleEntry));

            when(geocodingProvider.search("Berlin"))
                    .thenReturn(List.of());

            assertThatThrownBy(() ->
                    geocodingService.resolveLocation("Berlin")
            ).isExactlyInstanceOf(CityNotFoundException.class);
        }
    }
}
