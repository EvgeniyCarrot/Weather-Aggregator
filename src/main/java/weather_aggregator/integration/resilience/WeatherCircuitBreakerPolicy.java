package weather_aggregator.integration.resilience;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import weather_aggregator.exception.WeatherProviderException;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WeatherCircuitBreakerPolicy {

    public static boolean shouldIgnore(Throwable error) {

        if (!(error instanceof WeatherProviderException failure)) {
            return true;
        }

        return switch (failure.getFailureType()) {

            case TIMEOUT,
                 CONNECTION_ERROR,
                 NETWORK_ERROR,
                 SERVER_ERROR,
                 NON_RETRYABLE_SERVER_ERROR,
                 INVALID_RESPONSE,
                 RATE_LIMITED,
                 AUTHENTICATION_ERROR -> false;

            case BAD_REQUEST,
                 NOT_FOUND,
                 ACCESS_DENIED,
                 CLIENT_ERROR,
                 CIRCUIT_OPEN,
                 UNKNOWN -> true;
        };
    }
}