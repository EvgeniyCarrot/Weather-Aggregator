package weather_aggregator.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ProviderFailureType {
    TIMEOUT(true),
    CONNECTION_ERROR(true),
    NETWORK_ERROR(false),
    RATE_LIMITED(false),
    AUTHENTICATION_ERROR(false),
    ACCESS_DENIED(false),
    BAD_REQUEST(false),
    NOT_FOUND(false),
    CLIENT_ERROR(false),
    SERVER_ERROR(true),
    NON_RETRYABLE_SERVER_ERROR(false),
    INVALID_RESPONSE(false),
    UNKNOWN(false),
    CIRCUIT_OPEN(false);
    private final boolean retryable;
}
