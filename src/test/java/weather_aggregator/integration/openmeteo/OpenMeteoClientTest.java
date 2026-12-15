package weather_aggregator.integration.openmeteo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

public class OpenMeteoClientTest {

    private MockRestServiceServer mockServer;
    private OpenMeteoClient client;

    private final Location location = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.open-meteo.com");

        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new OpenMeteoClient(
                builder.build(),
                new OpenMeteoMapper()
        );
    }

    @Test
    @DisplayName("Тест должен проверить логику работы http клиента")
    void shouldRetrieveCurrentWeather() {

        mockServer.expect(method(HttpMethod.GET))
                .andExpect(queryParam("latitude", "52.52437"))
                .andExpect(queryParam("longitude", "13.41053"))
                .andExpect(queryParam("wind_speed_unit", "ms"))
                .andExpect(queryParam("timeformat", "unixtime"))
                .andRespond(withSuccess("""
                        {
                          "current": {
                            "time": 1797163200,
                            "temperature_2m": 5.2,
                            "apparent_temperature": 2.1,
                            "relative_humidity_2m": 78,
                            "wind_speed_10m": 3.5
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        WeatherData result = client.getWeatherData(location);

        assertThat(result.temperature()).isEqualTo(5.2);
        assertThat(result.humidity()).isEqualTo(78);
        assertThat(result.windSpeed()).isEqualTo(3.5);

        mockServer.verify();
    }

    @Test
    @DisplayName("Тест должен поймать ошибку, если внешний сервер отдал 503 статус")
    void shouldHandleProviderUnavailable() {

        mockServer.expect(method(HttpMethod.GET))
                .andRespond(withStatus(
                        HttpStatus.SERVICE_UNAVAILABLE
                ));

        assertThatThrownBy(
                () -> client.getWeatherData(location)
        ).isInstanceOf(ProviderUnavailableException.class)
                .hasCauseInstanceOf(
                        org.springframework.web.client
                                .HttpServerErrorException.class
                );

        mockServer.verify();
    }
}
