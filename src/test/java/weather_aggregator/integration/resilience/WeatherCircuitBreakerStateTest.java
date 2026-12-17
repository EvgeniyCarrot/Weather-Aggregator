package weather_aggregator.integration.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import weather_aggregator.config.CircuitBreakerProperties;
import weather_aggregator.config.WeatherCircuitBreakerConfiguration;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.WeatherSource;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.HALF_OPEN;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class WeatherCircuitBreakerStateTest {

    private CircuitBreaker breaker;

    @BeforeEach
    void setUp() {
        var properties = new CircuitBreakerProperties(10, 5, 50, Duration.ofMillis(100), 3);
        var configuration = new WeatherCircuitBreakerConfiguration();
        var config = configuration.weatherCircuitBreakerConfig(properties);
        var registry = configuration.weatherCircuitBreakerRegistry(config);
        breaker = new WeatherCircuitBreakers(registry).forProvider(WeatherSource.OPEN_METEO);
    }

    @Test
    @DisplayName("Две ошибки из пяти сохраняют CLOSED, три из шести открывают цепь")
    void opensExactlyAtThreshold() {
        success();
        success();
        success();
        timeout();
        timeout();

        assertThat(breaker.getMetrics().getFailureRate()).isEqualTo(40.0f);
        assertThat(breaker.getState()).isEqualTo(CLOSED);

        timeout();
        assertThat(breaker.getMetrics().getFailureRate()).isEqualTo(50.0f);
        assertThat(breaker.getState()).isEqualTo(OPEN);
    }

    @Test
    @DisplayName("Одиннадцатый результат вытесняет первую ошибку из окна")
    void evictsOldestFailure() {
        timeout();
        for (int i = 0; i < 9; i++) {
            success();
        }

        assertThat(breaker.getMetrics().getNumberOfBufferedCalls()).isEqualTo(10);
        assertThat(breaker.getMetrics().getFailureRate()).isEqualTo(10.0f);

        success();
        var metrics = breaker.getMetrics();
        assertThat(metrics.getNumberOfBufferedCalls()).isEqualTo(10);
        assertThat(metrics.getNumberOfFailedCalls()).isZero();
        assertThat(metrics.getNumberOfSuccessfulCalls()).isEqualTo(10);
        assertThat(metrics.getFailureRate()).isZero();
    }

    @Test
    @DisplayName("BAD_REQUEST не засчитывается в минимум из пяти вызовов")
    void ignoredFailureDoesNotReachMinimum() {
        timeout();
        timeout();
        timeout();
        success();
        failure(ProviderFailureType.BAD_REQUEST);

        assertThat(breaker.getMetrics().getNumberOfBufferedCalls()).isEqualTo(4);
        assertThat(breaker.getState()).isEqualTo(CLOSED);

        success();
        assertThat(breaker.getState()).isEqualTo(OPEN);
    }

    @Test
    @DisplayName("После паузы первый разрешенный вызов запускает HALF_OPEN")
    void firstCallAfterWaitStartsRecovery() {
        breaker.transitionToOpenState();
        assertThat(breaker.getCircuitBreakerConfig()
                .isAutomaticTransitionFromOpenToHalfOpenEnabled()).isFalse();

        await().pollDelay(Duration.ofMillis(150))
                .pollInterval(Duration.ofMillis(10))
                .atMost(Duration.ofSeconds(3))
                .until(() -> {
                    assertThat(breaker.getState()).isEqualTo(OPEN);
                    return breaker.tryAcquirePermission();
                });

        assertThat(breaker.getState()).isEqualTo(HALF_OPEN);
        breaker.onSuccess(1, TimeUnit.MILLISECONDS);
        success();
        assertThat(breaker.getState()).isEqualTo(HALF_OPEN);
        success();
        assertThat(breaker.getState()).isEqualTo(CLOSED);
    }

    @ParameterizedTest(name = "{0} ошибок из трех -> {1}")
    @CsvSource({"1, CLOSED", "2, OPEN"})
    @DisplayName("Решение по трем пробам при смешанном результате")
    void decidesAfterThreeProbes(int failedProbes, CircuitBreaker.State expected) {
        breaker.transitionToOpenState();
        breaker.transitionToHalfOpenState();

        timeout();
        success();
        assertThat(breaker.getState()).isEqualTo(HALF_OPEN);

        if (failedProbes == 2) {
            timeout();
        } else {
            success();
        }
        assertThat(breaker.getState()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Четвертый вызов отклоняется, пока три пробы не завершены")
    void limitsOutstandingProbes() {
        breaker.transitionToOpenState();
        breaker.transitionToHalfOpenState();
        for (int i = 0; i < 3; i++) {
            assertThat(breaker.tryAcquirePermission()).isTrue();
        }
        assertThat(breaker.tryAcquirePermission()).isFalse();

        for (int i = 0; i < 3; i++) {
            breaker.onSuccess(1, TimeUnit.MILLISECONDS);
        }
        assertThat(breaker.getState()).isEqualTo(CLOSED);
    }

    private void success() {
        breaker.executeSupplier(() -> "ok");
    }

    private void timeout() {
        failure(ProviderFailureType.TIMEOUT);
    }

    private void failure(ProviderFailureType type) {
        var error = new WeatherProviderException(WeatherSource.OPEN_METEO, type, "Test failure");
        assertThatThrownBy(() -> breaker.executeRunnable(() -> {
            throw error;
        })).isSameAs(error);
    }
}