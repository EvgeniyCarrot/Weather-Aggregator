package weather_aggregator.integration.error;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.UnknownContentTypeException;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.WeatherSource;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProviderErrorClassifier {

    public static WeatherProviderException classify(
            WeatherSource source,
            RestClientException exception
    ) {
        Objects.requireNonNull(
                source,
                "Weather source must not be null"
        );
        Objects.requireNonNull(
                exception,
                "Exception must not be null"
        );
        if (exception instanceof RestClientResponseException response) {
            return classifyHttpError(
                    source,
                    response.getStatusCode().value()
            );
        }

        if (hasCause(exception, HttpTimeoutException.class)
                || hasCause(exception, SocketTimeoutException.class)) {
            return new WeatherProviderException(
                    source,
                    ProviderFailureType.TIMEOUT,
                    providerName(source) + " request timed out"
            );
        }

        if (hasCause(exception, ConnectException.class)) {
            return new WeatherProviderException(
                    source,
                    ProviderFailureType.CONNECTION_ERROR,
                    providerName(source) + " connection failed"
            );
        }

        if (exception instanceof ResourceAccessException) {
            return new WeatherProviderException(
                    source,
                    ProviderFailureType.NETWORK_ERROR,
                    providerName(source) + " network error"
            );
        }

        if (exception instanceof UnknownContentTypeException
                || hasCause(
                exception,
                HttpMessageNotReadableException.class
        )) {
            return new WeatherProviderException(
                    source,
                    ProviderFailureType.INVALID_RESPONSE,
                    providerName(source) + " returned an invalid response"
            );
        }
        return new WeatherProviderException(
                source,
                ProviderFailureType.UNKNOWN,
                providerName(source) + " weather request failed"
        );
    }

    private static WeatherProviderException classifyHttpError(
            WeatherSource source,
            int status
    ) {
        ProviderFailureType failureType = switch (status) {
            case 400 -> ProviderFailureType.BAD_REQUEST;
            case 401 -> ProviderFailureType.AUTHENTICATION_ERROR;
            case 403 -> ProviderFailureType.ACCESS_DENIED;
            case 404 -> ProviderFailureType.NOT_FOUND;
            case 408 -> ProviderFailureType.TIMEOUT;
            case 429 -> ProviderFailureType.RATE_LIMITED;
            case 500, 502, 503, 504 ->
                    ProviderFailureType.SERVER_ERROR;
            default -> {
                if (status >= 400 && status < 500) {
                    yield ProviderFailureType.CLIENT_ERROR;
                }
                if (status >= 500 && status < 600) {
                    yield ProviderFailureType.NON_RETRYABLE_SERVER_ERROR;
                }
                yield ProviderFailureType.UNKNOWN;
            }
        };
        return new WeatherProviderException(
                source,
                failureType,
                status,
                providerName(source)
                        + " request failed with HTTP status "
                        + status
        );
    }

    private static boolean hasCause(
            Throwable exception,
            Class<? extends Throwable> expectedType
    ) {
        Set<Throwable> visited = Collections.newSetFromMap(
                new IdentityHashMap<>()
        );
        Throwable current = exception;
        while (current != null && visited.add(current)) {
            if (expectedType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
    private static String providerName(WeatherSource source) {
        return switch (source) {
            case OPEN_METEO -> "Open-Meteo";
            case OPEN_WEATHER -> "OpenWeather";
        };
    }
}