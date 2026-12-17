package weather_aggregator.integration.resilience;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.WeatherSource;

import static org.assertj.core.api.Assertions.assertThat;
import static weather_aggregator.integration.resilience
        .WeatherCircuitBreakerPolicy.shouldIgnore;

class WeatherCircuitBreakerPolicyTest {

    @ParameterizedTest(name = "{0} -> ignore={1}")
    @CsvSource({
            "TIMEOUT, false",
            "CONNECTION_ERROR, false",
            "NETWORK_ERROR, false",
            "SERVER_ERROR, false",
            "NON_RETRYABLE_SERVER_ERROR, false",
            "INVALID_RESPONSE, false",
            "RATE_LIMITED, false",
            "AUTHENTICATION_ERROR, false",
            "BAD_REQUEST, true",
            "NOT_FOUND, true",
            "ACCESS_DENIED, true",
            "CLIENT_ERROR, true",
            "CIRCUIT_OPEN, true",
            "UNKNOWN, true"
    })
    void classifiesProviderFailure(
            ProviderFailureType type,
            boolean expectedIgnore
    ) {

        var failure = new WeatherProviderException(
                WeatherSource.OPEN_WEATHER,
                type,
                "Test failure"
        );

        assertThat(shouldIgnore(failure))
                .isEqualTo(expectedIgnore);
    }

    @Test
    void ignoresErrorsOutsideTheWeatherProviderContract() {

        assertThat(shouldIgnore(
                new IllegalStateException("Internal error")
        )).isTrue();

        assertThat(shouldIgnore(
                new NullPointerException("Missing location")
        )).isTrue();

        assertThat(shouldIgnore(
                new ProviderUnavailableException("Geocoding timeout")
        )).isTrue();
    }
}