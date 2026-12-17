package weather_aggregator.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(
        prefix = "app.circuit-breaker",
        ignoreUnknownFields = false
)
public record CircuitBreakerProperties(
        @Min(1)
        int slidingWindowSize,
        @Min(1)
        int minimumNumberOfCalls,
        @Min(1)
        @Max(100)
        int failureRateThreshold,
        @NotNull
        Duration waitDurationInOpenState,
        @Min(1)
        int permittedNumberOfCallsInHalfOpenState
) {

    @AssertTrue(
            message = "minimum-number-of-calls must not exceed sliding-window-size"
    )
    public boolean isWindowConsistent() {

        return minimumNumberOfCalls <= slidingWindowSize;
    }

    @AssertTrue(
            message = "wait-duration-in-open-state must be at least 1 ms"
    )
    public boolean isWaitDurationValid() {

        return waitDurationInOpenState == null
                || waitDurationInOpenState.compareTo(
                Duration.ofMillis(1)
        ) >= 0;
    }
}