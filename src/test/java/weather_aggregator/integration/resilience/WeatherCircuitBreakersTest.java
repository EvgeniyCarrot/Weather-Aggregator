package weather_aggregator.integration.resilience;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import weather_aggregator.config.WeatherCircuitBreakerConfiguration;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static weather_aggregator.model.WeatherSource.OPEN_METEO;
import static weather_aggregator.model.WeatherSource.OPEN_WEATHER;

class WeatherCircuitBreakersTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            WeatherCircuitBreakerConfiguration.class,
                            WeatherCircuitBreakers.class
                    )
                    .withPropertyValues(
                            "app.circuit-breaker.sliding-window-size=10",
                            "app.circuit-breaker.minimum-number-of-calls=5",
                            "app.circuit-breaker.failure-rate-threshold=50",
                            "app.circuit-breaker.wait-duration-in-open-state=30s",
                            "app.circuit-breaker.permitted-number-of-calls-in-half-open-state=3"
                    );

    @Test
    @DisplayName("Ленивое создание и повторное использование Circuit Breaker")
    void createsOnlyRequestedBreakersAndReusesThem() {

        contextRunner.run(context -> {

            assertThat(context).hasNotFailed();

            assertThat(context)
                    .hasSingleBean(CircuitBreakerRegistry.class);

            var registry = context.getBean(
                    CircuitBreakerRegistry.class
            );

            var breakers = context.getBean(
                    WeatherCircuitBreakers.class
            );

            assertThat(registry.getAllCircuitBreakers())
                    .isEmpty();

            var primary = breakers.forProvider(OPEN_METEO);

            assertThat(primary.getName())
                    .isEqualTo("open-meteo");

            assertThat(breakers.forProvider(OPEN_METEO))
                    .isSameAs(primary);

            assertThat(registry.getAllCircuitBreakers())
                    .hasSize(1);

            var backup = breakers.forProvider(OPEN_WEATHER);

            assertThat(backup.getName())
                    .isEqualTo("open-weather");

            assertThat(backup)
                    .isNotSameAs(primary);

            assertThat(breakers.forProvider(OPEN_WEATHER))
                    .isSameAs(backup);

            assertThat(registry.getAllCircuitBreakers())
                    .hasSize(2);
        });
    }

    @Test
    @DisplayName("Блокировка Open-Meteo не должна блокировать OpenWeather")
    void primaryTimeoutsDoNotBlockBackup() {

        contextRunner.run(context -> {

            assertThat(context).hasNotFailed();

            var breakers = context.getBean(
                    WeatherCircuitBreakers.class
            );

            var backup = breakers.forProvider(OPEN_WEATHER);

            for (int i = 0; i < 5; i++) {

                var primary = breakers.forProvider(OPEN_METEO);

                assertThat(primary.getState())
                        .isEqualTo(CircuitBreaker.State.CLOSED);

                var timeout = new WeatherProviderException(
                        OPEN_METEO,
                        ProviderFailureType.TIMEOUT,
                        "Open-Meteo timed out"
                );

                assertThatThrownBy(() ->
                        primary.executeRunnable(() -> {
                            throw timeout;
                        })
                ).isSameAs(timeout);
            }

            var primary = breakers.forProvider(OPEN_METEO);

            assertThat(primary.getState())
                    .isEqualTo(CircuitBreaker.State.OPEN);

            assertThatThrownBy(() ->
                    primary.executeSupplier(() -> "unexpected")
            ).isInstanceOf(CallNotPermittedException.class);

            assertThat(backup.getState())
                    .isEqualTo(CircuitBreaker.State.CLOSED);

            assertThat(backup.executeSupplier(() -> "ok"))
                    .isEqualTo("ok");

            assertThat(backup.getMetrics()
                    .getNumberOfFailedCalls())
                    .isZero();

            assertThat(backup.getMetrics()
                    .getNumberOfSuccessfulCalls())
                    .isEqualTo(1);
        });
    }
}