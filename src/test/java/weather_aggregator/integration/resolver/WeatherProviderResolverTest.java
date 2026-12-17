package weather_aggregator.integration.resolver;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import weather_aggregator.exception.AllWeatherProvidersUnavailableException;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.resilience.WeatherCircuitBreakerExecutor;
import weather_aggregator.integration.resilience.WeatherCircuitBreakerPolicy;
import weather_aggregator.integration.resilience.WeatherCircuitBreakers;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static weather_aggregator.exception.ProviderFailureType.CIRCUIT_OPEN;
import static weather_aggregator.model.WeatherSource.OPEN_METEO;
import static weather_aggregator.model.WeatherSource.OPEN_WEATHER;

@ExtendWith(MockitoExtension.class)
class WeatherProviderResolverTest {

    @Mock
    private WeatherProvider primaryProvider;

    @Mock
    private WeatherProvider fallbackProvider;

    private WeatherProviderResolver resolver;
    private WeatherCircuitBreakers breakers;
    private WeatherCircuitBreakerExecutor executor;

    private static final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    private static final Instant OBSERVED_AT =
            Instant.parse("2026-12-15T08:00:00Z");

    private static final WeatherData PRIMARY_WEATHER =
            new WeatherData(
                    BERLIN,
                    5.2,
                    2.1,
                    78,
                    3.5,
                    OPEN_METEO,
                    OBSERVED_AT
            );

    private static final WeatherData FALLBACK_WEATHER =
            new WeatherData(
                    BERLIN,
                    5.5,
                    2.4,
                    80,
                    3.8,
                    OPEN_WEATHER,
                    OBSERVED_AT
            );

    @BeforeEach
    void setUp() {

        var config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .ignoreException(
                        WeatherCircuitBreakerPolicy::shouldIgnore
                )
                .build();

        breakers = new WeatherCircuitBreakers(
                CircuitBreakerRegistry.of(config)
        );

        executor = new WeatherCircuitBreakerExecutor(
                breakers
        );

        resolver = new WeatherProviderResolver(
                List.of(primaryProvider, fallbackProvider),
                executor
        );

        lenient().when(primaryProvider.getWeatherSource())
                .thenReturn(OPEN_METEO);

        lenient().when(fallbackProvider.getWeatherSource())
                .thenReturn(OPEN_WEATHER);
    }

    @Test
    @DisplayName("Получение данных от основного поставщика")
    void shouldReturnWeatherFromPrimaryProvider() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenReturn(PRIMARY_WEATHER);

        WeatherData result = resolver.getWeatherData(BERLIN);

        assertThat(result).isSameAs(PRIMARY_WEATHER);

        assertThat(result.weatherSource())
                .isEqualTo(OPEN_METEO);

        verify(primaryProvider).getWeatherData(BERLIN);

        verifyNoInteractions(fallbackProvider);
    }

    @Test
    @DisplayName("Переключение на резервного поставщика при таймауте")
    void shouldFallbackWhenPrimaryProviderTimesOut() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(primaryTimeout());

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenReturn(FALLBACK_WEATHER);

        WeatherData result = resolver.getWeatherData(BERLIN);

        assertThat(result).isSameAs(FALLBACK_WEATHER);

        assertThat(result.weatherSource())
                .isEqualTo(OPEN_WEATHER);

        verify(primaryProvider).getWeatherSource();

        verify(primaryProvider).getWeatherData(BERLIN);

        verify(fallbackProvider).getWeatherSource();

        verify(fallbackProvider).getWeatherData(BERLIN);

        verifyNoMoreInteractions(
                primaryProvider,
                fallbackProvider
        );
    }

    @ParameterizedTest
    @EnumSource(ProviderFailureType.class)
    @DisplayName("Переключение при каждой категории ошибки поставщика")
    void shouldFallbackForEveryProviderFailureType(
            ProviderFailureType failureType
    ) {

        var exception = new WeatherProviderException(
                OPEN_METEO,
                failureType,
                "Primary provider failed"
        );

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(exception);

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenReturn(FALLBACK_WEATHER);

        WeatherData result = resolver.getWeatherData(BERLIN);

        assertThat(result).isSameAs(FALLBACK_WEATHER);

        verify(primaryProvider).getWeatherData(BERLIN);

        verify(fallbackProvider).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Сохранение ошибок всех недоступных поставщиков")
    void shouldThrowWhenAllProvidersAreUnavailable() {

        var primaryFailure = primaryTimeout();

        var fallbackFailure = new WeatherProviderException(
                OPEN_WEATHER,
                ProviderFailureType.SERVER_ERROR,
                503,
                "OpenWeather service unavailable"
        );

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(primaryFailure);

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenThrow(fallbackFailure);

        assertThatThrownBy(() ->
                resolver.getWeatherData(BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .isInstanceOfSatisfying(
                        AllWeatherProvidersUnavailableException.class,
                        exception -> {

                            assertThat(exception.getFailures())
                                    .containsExactly(
                                            primaryFailure,
                                            fallbackFailure
                                    );

                            assertThat(exception.getSuppressed())
                                    .containsExactly(
                                            primaryFailure,
                                            fallbackFailure
                                    );
                        }
                );

        verify(primaryProvider).getWeatherData(BERLIN);

        verify(fallbackProvider).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Обработка отказа единственного поставщика")
    void shouldHandleSingleProviderFailure() {

        var singleProviderResolver =
                new WeatherProviderResolver(
                        List.of(primaryProvider),
                        executor
                );

        var exception = primaryTimeout();

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(exception);

        assertThatThrownBy(() ->
                singleProviderResolver.getWeatherData(BERLIN)
        )
                .isInstanceOfSatisfying(
                        AllWeatherProvidersUnavailableException.class,
                        failure -> {

                            assertThat(failure.getFailures())
                                    .containsExactly(exception);
                        }
                );

        verify(primaryProvider).getWeatherData(BERLIN);

        verifyNoInteractions(fallbackProvider);
    }

    @Test
    @DisplayName("Внутренняя ошибка не должна запускать Fallback")
    void shouldNotFallbackOnInternalException() {

        var exception = new IllegalStateException(
                "Internal application error"
        );

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(exception);

        assertThatThrownBy(() ->
                resolver.getWeatherData(BERLIN)
        ).isSameAs(exception);

        verify(primaryProvider).getWeatherData(BERLIN);

        verifyNoInteractions(fallbackProvider);
    }

    @Test
    @DisplayName("Отклонение отсутствующего местоположения")
    void shouldRejectNullLocation() {

        assertThatThrownBy(() ->
                resolver.getWeatherData(null)
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Location must not be null");

        verifyNoInteractions(
                primaryProvider,
                fallbackProvider
        );
    }

    @Test
    @DisplayName("Отклонение пустого списка поставщиков")
    void shouldRejectEmptyProviderList() {

        assertThatThrownBy(() ->
                new WeatherProviderResolver(List.of(), executor)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(
                        "At least one weather provider must be configured"
                );
    }

    @Test
    @DisplayName("Соблюдение порядка обращения к поставщикам")
    void shouldCallProvidersInOrder() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(primaryTimeout());

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenReturn(FALLBACK_WEATHER);

        resolver.getWeatherData(BERLIN);

        var order = inOrder(
                primaryProvider,
                fallbackProvider
        );

        order.verify(primaryProvider)
                .getWeatherData(BERLIN);

        order.verify(fallbackProvider)
                .getWeatherData(BERLIN);

        order.verifyNoMoreInteractions();
    }

    @Test
    @DisplayName("Возврат к основному поставщику при следующем запросе")
    void shouldTryPrimaryProviderAgainOnNextRequest() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(primaryTimeout())
                .thenReturn(PRIMARY_WEATHER);

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenReturn(FALLBACK_WEATHER);

        WeatherData first = resolver.getWeatherData(BERLIN);

        WeatherData second = resolver.getWeatherData(BERLIN);

        assertThat(first).isSameAs(FALLBACK_WEATHER);

        assertThat(second).isSameAs(PRIMARY_WEATHER);

        verify(primaryProvider, times(2))
                .getWeatherData(BERLIN);

        verify(fallbackProvider, times(1))
                .getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Отклонение null вместо WeatherData")
    void shouldRejectNullWeatherData() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenReturn(null);

        assertThatThrownBy(() ->
                resolver.getWeatherData(BERLIN)
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage(
                        "Weather provider must not return null"
                );

        verifyNoInteractions(fallbackProvider);
    }

    private WeatherProviderException primaryTimeout() {

        return new WeatherProviderException(
                OPEN_METEO,
                ProviderFailureType.TIMEOUT,
                "Open-Meteo request timed out"
        );
    }

    @Test
    @DisplayName("Шестой запрос пропускает заблокированного поставщика")
    void sixthRequestSkipsPrimaryAfterFiveTimeouts() {

        when(primaryProvider.getWeatherData(BERLIN))
                .thenThrow(timeout());

        when(fallbackProvider.getWeatherData(BERLIN))
                .thenReturn(FALLBACK_WEATHER);

        for (int i = 0; i < 6; i++) {

            assertThat(resolver.getWeatherData(BERLIN))
                    .isSameAs(FALLBACK_WEATHER);
        }

        verify(primaryProvider, times(5))
                .getWeatherData(BERLIN);

        verify(fallbackProvider, times(6))
                .getWeatherData(BERLIN);

        assertThat(
                breakers.forProvider(OPEN_METEO)
                        .getMetrics()
                        .getNumberOfNotPermittedCalls()
        ).isEqualTo(1);
    }

    private WeatherProviderException timeout() {

        return new WeatherProviderException(
                OPEN_METEO,
                ProviderFailureType.TIMEOUT,
                "Timeout"
        );
    }

    @Test
    @DisplayName("Блокировка обоих поставщиков без HTTP-запросов")
    void bothOpenProduceTwoLocalRejections() {

        breakers.forProvider(OPEN_METEO)
                .transitionToOpenState();

        breakers.forProvider(OPEN_WEATHER)
                .transitionToOpenState();

        assertThatThrownBy(() ->
                resolver.getWeatherData(BERLIN)
        )
                .isInstanceOfSatisfying(
                        AllWeatherProvidersUnavailableException.class,
                        exception -> {

                            assertThat(exception.getFailures())
                                    .extracting(
                                            WeatherProviderException::getSource
                                    )
                                    .containsExactly(
                                            OPEN_METEO,
                                            OPEN_WEATHER
                                    );

                            assertThat(exception.getFailures())
                                    .allSatisfy(failure -> {

                                        assertThat(failure.getFailureType())
                                                .isEqualTo(CIRCUIT_OPEN);

                                        assertThat(failure.getHttpStatus())
                                                .isNull();

                                        assertThat(failure.isRetryable())
                                                .isFalse();
                                    });
                        }
                );

        verify(primaryProvider, never())
                .getWeatherData(any());

        verify(fallbackProvider, never())
                .getWeatherData(any());
    }
}