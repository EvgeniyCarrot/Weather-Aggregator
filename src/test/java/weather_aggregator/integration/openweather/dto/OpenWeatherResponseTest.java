package weather_aggregator.integration.openweather.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Десериализация ответа OpenWeather")
class OpenWeatherResponseTest {

    private final JsonMapper jsonMapper =
            JsonMapper.builder()
                    .enable(
                            DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES
                    )
                    .build();

    @Nested
    @DisplayName("Корректные ответы OpenWeather")
    class SuccessfulDeserializationTests {

        @Test
        @DisplayName("Десериализация полного ответа OpenWeather")
        void shouldDeserializeFullResponse() {

            String json = """
                    {
                      "coord": {
                        "lon": 13.41053,
                        "lat": 52.52437
                      },
                      "weather": [
                        {
                          "id": 803,
                          "main": "Clouds",
                          "description": "broken clouds",
                          "icon": "04d"
                        }
                      ],
                      "base": "stations",
                      "main": {
                        "temp": 5.2,
                        "feels_like": 2.1,
                        "temp_min": 3.8,
                        "temp_max": 6.4,
                        "pressure": 1014,
                        "humidity": 78
                      },
                      "visibility": 10000,
                      "wind": {
                        "speed": 3.5,
                        "deg": 240,
                        "gust": 5.7
                      },
                      "clouds": {
                        "all": 75
                      },
                      "dt": 1797163200,
                      "sys": {
                        "country": "DE"
                      },
                      "timezone": 3600,
                      "name": "Berlin",
                      "cod": 200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response).isNotNull();

            assertThat(response.main()).isNotNull();

            assertThat(response.main().temperature())
                    .isEqualTo(5.2);

            assertThat(response.main().feelsLike())
                    .isEqualTo(2.1);

            assertThat(response.main().humidity())
                    .isEqualTo(78);

            assertThat(response.wind()).isNotNull();

            assertThat(response.wind().speed())
                    .isEqualTo(3.5);

            assertThat(response.timestamp())
                    .isEqualTo(1797163200L);
        }

        @Test
        @DisplayName("Десериализация минимального ответа")
        void shouldDeserializeMinimalResponse() {

            String json = """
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

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            OpenWeatherResponse expected =
                    new OpenWeatherResponse(
                            new OpenWeatherMainDto(
                                    5.2,
                                    2.1,
                                    78
                            ),
                            new OpenWeatherWindDto(3.5),
                            1797163200L
                    );

            assertThat(response).isEqualTo(expected);
        }

        @Test
        @DisplayName("Игнорирование неизвестных полей внешнего API")
        void shouldIgnoreUnknownProperties() {

            String json = """
                    {
                      "main": {
                        "temp": 5.2,
                        "feels_like": 2.1,
                        "humidity": 78,
                        "unknown_main_field": 123
                      },
                      "wind": {
                        "speed": 3.5,
                        "unknown_wind_field": true
                      },
                      "dt": 1797163200,
                      "unknown_root_field": "new value"
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main().temperature())
                    .isEqualTo(5.2);

            assertThat(response.wind().speed())
                    .isEqualTo(3.5);

            assertThat(response.timestamp())
                    .isEqualTo(1797163200L);
        }

        @Test
        @DisplayName("Сохранение корректных нулевых значений")
        void shouldPreserveZeroValues() {

            String json = """
                    {
                      "main": {
                        "temp": 0.0,
                        "feels_like": 0.0,
                        "humidity": 0
                      },
                      "wind": {
                        "speed": 0.0
                      },
                      "dt": 1797163200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main().temperature())
                    .isZero();

            assertThat(response.main().feelsLike())
                    .isZero();

            assertThat(response.main().humidity())
                    .isZero();

            assertThat(response.wind().speed())
                    .isZero();
        }

        @Test
        @DisplayName("Десериализация отрицательной температуры")
        void shouldDeserializeNegativeTemperature() {

            String json = """
                    {
                      "main": {
                        "temp": -15.7,
                        "feels_like": -21.4,
                        "humidity": 85
                      },
                      "wind": {
                        "speed": 6.2
                      },
                      "dt": 1797163200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main().temperature())
                    .isEqualTo(-15.7);

            assertThat(response.main().feelsLike())
                    .isEqualTo(-21.4);
        }
    }

    @Nested
    @DisplayName("Неполные ответы OpenWeather")
    class MissingFieldsTests {

        @Test
        @DisplayName("Отсутствие объекта main")
        void shouldDeserializeResponseWithoutMain() {

            String json = """
                    {
                      "wind": {
                        "speed": 3.5
                      },
                      "dt": 1797163200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main()).isNull();

            assertThat(response.wind()).isNotNull();

            assertThat(response.timestamp())
                    .isEqualTo(1797163200L);
        }

        @Test
        @DisplayName("Отсутствие объекта wind")
        void shouldDeserializeResponseWithoutWind() {

            String json = """
                    {
                      "main": {
                        "temp": 5.2,
                        "feels_like": 2.1,
                        "humidity": 78
                      },
                      "dt": 1797163200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main()).isNotNull();

            assertThat(response.wind()).isNull();
        }

        @Test
        @DisplayName("Отсутствие времени расчета данных")
        void shouldDeserializeResponseWithoutTimestamp() {

            String json = """
                    {
                      "main": {
                        "temp": 5.2,
                        "feels_like": 2.1,
                        "humidity": 78
                      },
                      "wind": {
                        "speed": 3.5
                      }
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.timestamp()).isNull();
        }

        @Test
        @DisplayName("Отсутствующие показатели сохраняются как null")
        void shouldPreserveMissingValuesAsNull() {

            String json = """
                    {
                      "main": {
                        "temp": 5.2
                      },
                      "wind": {},
                      "dt": 1797163200
                    }
                    """;

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response.main().temperature())
                    .isEqualTo(5.2);

            assertThat(response.main().feelsLike())
                    .isNull();

            assertThat(response.main().humidity())
                    .isNull();

            assertThat(response.wind().speed())
                    .isNull();
        }

        @Test
        @DisplayName("Десериализация пустого JSON-объекта")
        void shouldDeserializeEmptyJsonObject() {

            String json = "{}";

            OpenWeatherResponse response =
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    );

            assertThat(response).isNotNull();

            assertThat(response.main()).isNull();

            assertThat(response.wind()).isNull();

            assertThat(response.timestamp()).isNull();
        }
    }

    @Nested
    @DisplayName("Некорректные ответы OpenWeather")
    class InvalidResponseTests {

        @Test
        @DisplayName("Ошибка десериализации поврежденного JSON")
        void shouldRejectMalformedJson() {

            String json = """
                    {
                      "main": {
                        "temp": 5.2
                    """;

            assertThatThrownBy(() ->
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    )
            ).isInstanceOf(JacksonException.class);
        }

        @Test
        @DisplayName("Ошибка десериализации некорректного типа температуры")
        void shouldRejectInvalidTemperatureType() {

            String json = """
                    {
                      "main": {
                        "temp": "invalid-temperature",
                        "feels_like": 2.1,
                        "humidity": 78
                      },
                      "wind": {
                        "speed": 3.5
                      },
                      "dt": 1797163200
                    }
                    """;

            assertThatThrownBy(() ->
                    jsonMapper.readValue(
                            json,
                            OpenWeatherResponse.class
                    )
            ).isInstanceOf(JacksonException.class);
        }
    }
}