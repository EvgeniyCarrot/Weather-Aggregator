package weather_aggregator.integration.openweather;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import weather_aggregator.config.OpenWeatherProperties;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.net.SocketTimeoutException;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OpenWeatherClientTest {

    private static final String BASE_URL =
            "https://api.openweathermap.org";

    private static final String API_KEY =
            "test-api-key";

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final String VALID_RESPONSE = """
            {
              "main": {
                "temp": 5.2,
                "feels_like": 2.1,
                "humidity": 78
              },
              "wind": {
                "speed": 3.5
              },
              "dt": 1797163200
            }
            """;

    private MockRestServiceServer server;
    private OpenWeatherClient client;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(BASE_URL);

        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        OpenWeatherProperties properties =
                new OpenWeatherProperties();

        properties.setApiKey(API_KEY);

        client = new OpenWeatherClient(
                builder.build(),
                new OpenWeatherMapper(),
                properties
        );
    }

    @Test
    @DisplayName("Получение текущей погоды от OpenWeather")
    void shouldRetrieveCurrentWeather() {

        server.expect(method(HttpMethod.GET))
                .andExpect(request -> {
                    assertThat(request.getURI().getPath())
                            .isEqualTo("/data/2.5/weather");

                    assertThat(request.getURI().getHost())
                            .isEqualTo("api.openweathermap.org");
                })
                .andExpect(queryParam("lat", "52.52437"))
                .andExpect(queryParam("lon", "13.41053"))
                .andExpect(queryParam("units", "metric"))
                .andExpect(queryParam("appid", API_KEY))
                .andExpect(header(
                        "Accept",
                        MediaType.APPLICATION_JSON_VALUE
                ))
                .andRespond(withSuccess(
                        VALID_RESPONSE,
                        MediaType.APPLICATION_JSON
                ));

        WeatherData result = client.getWeatherData(BERLIN);

        assertThat(result).isNotNull();

        assertThat(result.location())
                .isSameAs(BERLIN);

        assertThat(result.temperature())
                .isEqualTo(5.2);

        assertThat(result.feelsLike())
                .isEqualTo(2.1);

        assertThat(result.humidity())
                .isEqualTo(78);

        assertThat(result.windSpeed())
                .isEqualTo(3.5);

        assertThat(result.weatherSource())
                .isEqualTo(WeatherSource.OPEN_WEATHER);

        assertThat(result.observedAt())
                .isEqualTo(Instant.ofEpochSecond(1797163200L));

        server.verify();
    }

    @Test
    @DisplayName("Определение источника погодных данных")
    void shouldReturnOpenWeatherSource() {

        assertThat(client.getWeatherSource())
                .isEqualTo(WeatherSource.OPEN_WEATHER);

        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
            "400, BAD_REQUEST, false",
            "401, AUTHENTICATION_ERROR, false",
            "403, ACCESS_DENIED, false",
            "404, NOT_FOUND, false",
            "429, RATE_LIMITED, false",
            "500, SERVER_ERROR, true",
            "502, SERVER_ERROR, true",
            "503, SERVER_ERROR, true",
            "504, SERVER_ERROR, true"
    })
    @DisplayName("Классификация HTTP-ошибок OpenWeather")
    void shouldHandleHttpErrors(
            int statusCode,
            ProviderFailureType expectedType,
            boolean retryable
    ) {

        server.expect(method(HttpMethod.GET))
                .andRespond(withStatus(
                        HttpStatus.valueOf(statusCode)
                ));

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOfSatisfying(
                        WeatherProviderException.class,
                        exception -> {

                            assertThat(exception.getSource())
                                    .isEqualTo(WeatherSource.OPEN_WEATHER);

                            assertThat(exception.getFailureType())
                                    .isEqualTo(expectedType);

                            assertThat(exception.getHttpStatus())
                                    .isEqualTo(statusCode);

                            assertThat(exception.isRetryable())
                                    .isEqualTo(retryable);
                        }
                );

        server.verify();
    }

    @Test
    @DisplayName("Обработка пустого тела ответа")
    void shouldRejectEmptyResponse() {

        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess());

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("Incomplete OpenWeather response");

        server.verify();
    }

    @Test
    @DisplayName("Обработка неполного ответа OpenWeather")
    void shouldRejectIncompleteResponse() {

        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "main": {
                            "temp": 5.2,
                            "humidity": 78,
                            "feels_like": 2.1
                          },
                          "dt": 1797163200
                        }
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("Incomplete OpenWeather response");

        server.verify();
    }

    @Test
    @DisplayName("Классификация некорректного JSON OpenWeather")
    void shouldRejectMalformedJson() {

        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                        {
                          "main": {
                            "temp": 5.2,
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOfSatisfying(
                        WeatherProviderException.class,
                        exception -> {

                            assertThat(exception.getFailureType())
                                    .isEqualTo(
                                            ProviderFailureType.INVALID_RESPONSE
                                    );

                            assertThat(exception.getSource())
                                    .isEqualTo(WeatherSource.OPEN_WEATHER);

                            assertThat(exception.isRetryable())
                                    .isFalse();
                        }
                );

        server.verify();
    }

    @Test
    @DisplayName("Классификация таймаута OpenWeather")
    void shouldHandleTimeout() {

        server.expect(method(HttpMethod.GET))
                .andRespond(withException(
                        new SocketTimeoutException("Read timed out")
                ));

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOfSatisfying(
                        WeatherProviderException.class,
                        exception -> {

                            assertThat(exception.getSource())
                                    .isEqualTo(WeatherSource.OPEN_WEATHER);

                            assertThat(exception.getFailureType())
                                    .isEqualTo(ProviderFailureType.TIMEOUT);

                            assertThat(exception.isRetryable())
                                    .isTrue();

                            assertThat(exception.getHttpStatus())
                                    .isNull();
                        }
                );

        server.verify();
    }

    @Test
    @DisplayName("Исключение не должно содержать API Key")
    void shouldNotExposeApiKeyInException() {

        server.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {
                                  "cod": 401,
                                  "message": "Invalid API key: test-api-key"
                                }
                                """));

        assertThatThrownBy(() ->
                client.getWeatherData(BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageNotContaining(API_KEY)
                .hasNoCause();

        server.verify();
    }

    @Test
    @DisplayName("Отклонение отсутствующего местоположения")
    void shouldRejectNullLocation() {

        assertThatThrownBy(() ->
                client.getWeatherData(null)
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Location must not be null");

        server.verify();
    }
}
