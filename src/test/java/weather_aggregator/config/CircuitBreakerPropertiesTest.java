package weather_aggregator.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CircuitBreakerPropertiesTest {
    private static final String PREFIX = "app.circuit-breaker.";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            WeatherCircuitBreakerConfiguration.class
                    )
                    .withPropertyValues(
                            PREFIX + "sliding-window-size=10",
                            PREFIX + "minimum-number-of-calls=5",
                            PREFIX + "failure-rate-threshold=50",
                            PREFIX + "wait-duration-in-open-state=30s",
                            PREFIX + "permitted-number-of-calls-in-half-open-state=3"
                    );

    @Test
    @DisplayName("Регистрация настроек Circuit Breaker")
    void shouldRegisterCircuitBreakerProperties() {

        contextRunner.run(context -> {

            assertThat(context).hasNotFailed();

            assertThat(context)
                    .hasSingleBean(CircuitBreakerProperties.class);

            assertThat(context)
                    .hasSingleBean(CircuitBreakerConfig.class);

            var properties = context.getBean(
                    CircuitBreakerProperties.class
            );

            assertThat(properties.slidingWindowSize())
                    .isEqualTo(10);

            assertThat(properties.minimumNumberOfCalls())
                    .isEqualTo(5);

            assertThat(properties.failureRateThreshold())
                    .isEqualTo(50);

            assertThat(properties.waitDurationInOpenState())
                    .isEqualTo(Duration.ofSeconds(30));

            assertThat(properties.permittedNumberOfCallsInHalfOpenState())
                    .isEqualTo(3);

            var config = context.getBean(
                    CircuitBreakerConfig.class
            );

            assertThat(config.getSlidingWindowType())
                    .isEqualTo(
                            CircuitBreakerConfig.SlidingWindowType.COUNT_BASED
                    );

            assertThat(config.getSlidingWindowSize())
                    .isEqualTo(10);

            assertThat(config.getMinimumNumberOfCalls())
                    .isEqualTo(5);

            assertThat(config.getFailureRateThreshold())
                    .isEqualTo(50.0f);

            assertThat(config.getPermittedNumberOfCallsInHalfOpenState())
                    .isEqualTo(3);

            assertThat(config.isAutomaticTransitionFromOpenToHalfOpenEnabled())
                    .isFalse();
        });
    }

    @Test
    @DisplayName("Поддержка граничных значений конфигурации")
    void shouldAcceptBoundaryValues() {

        contextRunner
                .withPropertyValues(
                        PREFIX + "minimum-number-of-calls=10",
                        PREFIX + "failure-rate-threshold=100"
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    var config = context.getBean(
                            CircuitBreakerConfig.class
                    );

                    assertThat(config.getMinimumNumberOfCalls())
                            .isEqualTo(10);

                    assertThat(config.getFailureRateThreshold())
                            .isEqualTo(100.0f);
                });
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({
            "sliding-window-size, 0, slidingWindowSize",
            "minimum-number-of-calls, 0, minimumNumberOfCalls",
            "minimum-number-of-calls, 11, minimum-number-of-calls must not exceed sliding-window-size",
            "failure-rate-threshold, 0, failureRateThreshold",
            "failure-rate-threshold, 101, failureRateThreshold",
            "wait-duration-in-open-state, 0s, wait-duration-in-open-state must be at least 1 ms",
            "wait-duration-in-open-state, -1s, wait-duration-in-open-state must be at least 1 ms",
            "permitted-number-of-calls-in-half-open-state, 0, permittedNumberOfCallsInHalfOpenState"
    })
    @DisplayName("Отклонение некорректной конфигурации")
    void shouldRejectInvalidSettings(
            String key,
            String value,
            String expected
    ) {
        contextRunner
                .withPropertyValues(
                        PREFIX + key + "=" + value
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "BindValidationException"
                            )
                            .hasStackTraceContaining(expected);
                });
    }

    @Test
    @DisplayName("Отклонение неизвестного свойства конфигурации")
    void shouldRejectUnknownProperty() {
        contextRunner
                .withPropertyValues(
                        PREFIX + "sliding-window-szie=20"
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "sliding-window-szie"
                            );
                });
    }
}