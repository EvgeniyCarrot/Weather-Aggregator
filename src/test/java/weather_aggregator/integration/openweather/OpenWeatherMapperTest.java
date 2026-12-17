package weather_aggregator.integration.openweather;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.openweather.dto.OpenWeatherMainDto;
import weather_aggregator.integration.openweather.dto.OpenWeatherResponse;
import weather_aggregator.integration.openweather.dto.OpenWeatherWindDto;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenWeatherMapperTest {

    private final OpenWeatherMapper mapper =
            new OpenWeatherMapper();

    private static final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    private static final OpenWeatherMainDto MAIN =
            new OpenWeatherMainDto(
                    5.2,
                    2.1,
                    78
            );

    private static final OpenWeatherWindDto WIND =
            new OpenWeatherWindDto(3.5);

    private static final Long TIMESTAMP = 1797163200L;

    private static final OpenWeatherResponse RESPONSE =
            new OpenWeatherResponse(
                    MAIN,
                    WIND,
                    TIMESTAMP
            );

    @Test
    @DisplayName("Преобразование ответа OpenWeather в WeatherData")
    void shouldMapWeatherData() {

        WeatherData result = mapper.toWeatherData(
                RESPONSE,
                BERLIN
        );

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
                .isEqualTo(Instant.ofEpochSecond(TIMESTAMP));
    }

    @Test
    @DisplayName("Отклонение пустого ответа OpenWeather")
    void shouldRejectNullResponse() {

        assertThatThrownBy(() ->
                mapper.toWeatherData(null, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("Incomplete OpenWeather response");
    }

    @Test
    @DisplayName("Отклонение ответа без объекта main")
    void shouldRejectMissingMain() {

        var response = new OpenWeatherResponse(
                null,
                WIND,
                TIMESTAMP
        );

        assertThatThrownBy(() ->
                mapper.toWeatherData(response, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("Incomplete OpenWeather response");
    }

    @Test
    @DisplayName("Отклонение ответа без объекта wind")
    void shouldRejectMissingWind() {

        var response = new OpenWeatherResponse(
                MAIN,
                null,
                TIMESTAMP
        );

        assertThatThrownBy(() ->
                mapper.toWeatherData(response, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("Incomplete OpenWeather response");
    }

    @Test
    @DisplayName("Передача ошибки валидации погодных данных")
    void shouldPropagateValidationException() {

        var response = new OpenWeatherResponse(
                new OpenWeatherMainDto(
                        null,
                        2.1,
                        78
                ),
                WIND,
                TIMESTAMP
        );

        assertThatThrownBy(() ->
                mapper.toWeatherData(response, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid temperature")
                .hasMessageContaining("OPEN_WEATHER");
    }
}