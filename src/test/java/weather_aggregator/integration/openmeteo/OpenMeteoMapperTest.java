package weather_aggregator.integration.openmeteo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoCurrentWeatherDto;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenMeteoMapperTest {

    private final OpenMeteoMapper mapper =
            new OpenMeteoMapper();

    private static final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    private static final Long TIMESTAMP = 1797163200L;

    private static final OpenMeteoCurrentWeatherDto CURRENT =
            new OpenMeteoCurrentWeatherDto(
                    TIMESTAMP,
                    5.2,
                    2.1,
                    78,
                    3.5
            );

    private static final OpenMeteoWeatherResponse RESPONSE =
            new OpenMeteoWeatherResponse(CURRENT);

    @Test
    @DisplayName("Преобразование ответа Open-Meteo в WeatherData")
    void shouldMapWeatherResponse() {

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
                .isEqualTo(WeatherSource.OPEN_METEO);

        assertThat(result.observedAt())
                .isEqualTo(Instant.ofEpochSecond(TIMESTAMP));
    }

    @Test
    @DisplayName("Отклонение пустого ответа Open-Meteo")
    void shouldRejectNullResponse() {

        assertThatThrownBy(() ->
                mapper.toWeatherData(null, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage(
                        "Current Open-Meteo response is missing"
                );
    }

    @Test
    @DisplayName("Отклонение ответа без объекта current")
    void shouldRejectMissingCurrentWeather() {

        var response = new OpenMeteoWeatherResponse(null);

        assertThatThrownBy(() ->
                mapper.toWeatherData(response, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage(
                        "Current Open-Meteo response is missing"
                );
    }

    @Test
    @DisplayName("Передача ошибки при отсутствии температуры")
    void shouldRejectMissingTemperature() {

        var current = new OpenMeteoCurrentWeatherDto(
                TIMESTAMP,
                null,
                2.1,
                78,
                3.5
        );

        var response = new OpenMeteoWeatherResponse(current);

        assertThatThrownBy(() ->
                mapper.toWeatherData(response, BERLIN)
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid temperature")
                .hasMessageContaining("OPEN_METEO");
    }
}