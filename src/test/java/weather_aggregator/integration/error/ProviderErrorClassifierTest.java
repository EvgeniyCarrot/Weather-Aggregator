package weather_aggregator.integration.error;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.HttpInputMessage;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.WeatherSource;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class ProviderErrorClassifierTest {

    private static final WeatherSource SOURCE =
            WeatherSource.OPEN_WEATHER;

    private static final String API_KEY =
            "secret-test-api-key";

    @ParameterizedTest
    @CsvSource({
            "400, BAD_REQUEST, false",
            "401, AUTHENTICATION_ERROR, false",
            "403, ACCESS_DENIED, false",
            "404, NOT_FOUND, false",
            "408, TIMEOUT, true",
            "409, CLIENT_ERROR, false",
            "422, CLIENT_ERROR, false",
            "429, RATE_LIMITED, false",
            "500, SERVER_ERROR, true",
            "501, NON_RETRYABLE_SERVER_ERROR, false",
            "502, SERVER_ERROR, true",
            "503, SERVER_ERROR, true",
            "504, SERVER_ERROR, true",
            "505, NON_RETRYABLE_SERVER_ERROR, false"
    })
    @DisplayName("Классификация HTTP-ошибок поставщика")
    void shouldClassifyHttpErrors(
            int status,
            ProviderFailureType expectedType,
            boolean retryable
    ) {

        HttpStatus httpStatus = HttpStatus.valueOf(status);

        RestClientResponseException exception =
                httpStatus.is4xxClientError()
                        ? new HttpClientErrorException(httpStatus)
                        : new HttpServerErrorException(httpStatus);

        WeatherProviderException result =
                ProviderErrorClassifier.classify(
                        SOURCE,
                        exception
                );

        assertThat(result.getSource())
                .isEqualTo(SOURCE);

        assertThat(result.getFailureType())
                .isEqualTo(expectedType);

        assertThat(result.getHttpStatus())
                .isEqualTo(status);

        assertThat(result.isRetryable())
                .isEqualTo(retryable);

        assertThat(result.getCause())
                .isNull();
    }

    @Test
    @DisplayName("Классификация HttpTimeoutException")
    void shouldClassifyHttpTimeout() {

        var exception = new ResourceAccessException(
                "Request failed",
                new HttpTimeoutException("Request timed out")
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.TIMEOUT);

        assertThat(result.isRetryable()).isTrue();

        assertThat(result.getHttpStatus()).isNull();
    }

    @Test
    @DisplayName("Классификация таймаута подключения")
    void shouldClassifyConnectionTimeout() {

        var exception = new ResourceAccessException(
                "Connection failed",
                new HttpConnectTimeoutException("Connect timeout")
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.TIMEOUT);

        assertThat(result.isRetryable()).isTrue();
    }

    @Test
    @DisplayName("Классификация SocketTimeoutException")
    void shouldClassifySocketTimeout() {

        var exception = new ResourceAccessException(
                "Request failed",
                new SocketTimeoutException("Read timed out")
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.TIMEOUT);

        assertThat(result.isRetryable()).isTrue();
    }

    @Test
    @DisplayName("Поиск таймаута во вложенных исключениях")
    void shouldFindNestedTimeoutException() {

        var exception = new ResourceAccessException(
                "Request failed",
                new IOException(
                        "Transport error",
                        new SocketTimeoutException("Read timed out")
                )
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.TIMEOUT);

        assertThat(result.isRetryable()).isTrue();
    }

    @Test
    @DisplayName("Классификация ошибки установления соединения")
    void shouldClassifyConnectionError() {

        var exception = new ResourceAccessException(
                "Request failed",
                new ConnectException("Connection refused")
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.CONNECTION_ERROR);

        assertThat(result.isRetryable()).isTrue();

        assertThat(result.getHttpStatus()).isNull();
    }

    @Test
    @DisplayName("Классификация прочих сетевых ошибок")
    void shouldClassifyNetworkError() {

        var exception = new ResourceAccessException(
                "Request failed",
                new IOException("Network error")
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.NETWORK_ERROR);

        assertThat(result.isRetryable()).isFalse();
    }

    @Test
    @DisplayName("Классификация ошибки десериализации")
    void shouldClassifyInvalidResponse() {

        var cause = new HttpMessageNotReadableException(
                "Invalid JSON",
                mock(HttpInputMessage.class)
        );

        var exception = new RestClientException(
                "Response extraction failed",
                cause
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.INVALID_RESPONSE);

        assertThat(result.isRetryable()).isFalse();

        assertThat(result.getHttpStatus()).isNull();
    }

    @Test
    @DisplayName("Классификация неизвестной ошибки")
    void shouldClassifyUnknownError() {

        var exception = new RestClientException(
                "Unexpected error"
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.UNKNOWN);

        assertThat(result.isRetryable()).isFalse();

        assertThat(result.getHttpStatus()).isNull();
    }

    @Test
    @DisplayName("Сохранение источника погодных данных")
    void shouldPreserveWeatherSource() {

        var exception = new HttpServerErrorException(
                HttpStatus.SERVICE_UNAVAILABLE
        );

        var result = ProviderErrorClassifier.classify(
                WeatherSource.OPEN_METEO,
                exception
        );

        assertThat(result.getSource())
                .isEqualTo(WeatherSource.OPEN_METEO);

        assertThat(result.getFailureType())
                .isEqualTo(ProviderFailureType.SERVER_ERROR);

        assertThat(result.getHttpStatus())
                .isEqualTo(503);
    }

    @Test
    @DisplayName("Исключение не должно содержать API Key")
    void shouldNotExposeApiKey() {

        var exception = new ResourceAccessException(
                "Request failed: https://example.com?appid=" + API_KEY,
                new IOException("Secret: " + API_KEY)
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result.getMessage())
                .doesNotContain(API_KEY);

        assertThat(result.getCause()).isNull();
    }

    @Test
    @DisplayName("Совместимость с ProviderUnavailableException")
    void shouldRemainCompatibleWithParentException() {

        var exception = new HttpServerErrorException(
                HttpStatus.SERVICE_UNAVAILABLE
        );

        var result = ProviderErrorClassifier.classify(
                SOURCE,
                exception
        );

        assertThat(result)
                .isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    @DisplayName("Отклонение отсутствующего поставщика")
    void shouldRejectNullSource() {

        assertThatThrownBy(() ->
                ProviderErrorClassifier.classify(
                        null,
                        new RestClientException("Error")
                )
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Weather source must not be null");
    }

    @Test
    @DisplayName("Отклонение отсутствующего исключения")
    void shouldRejectNullException() {

        assertThatThrownBy(() ->
                ProviderErrorClassifier.classify(SOURCE, null)
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Exception must not be null");
    }
}