package weather_aggregator.integration.openmeteo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoCurrentWeatherDto;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class OpenMeteoMapperTest {

    private final OpenMeteoMapper openMeteoMapper = new OpenMeteoMapper();

    private final Location location = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053);

    @Test
    @DisplayName("Тест должен смаппить ответ")
    void shouldMapWeatherResponse() {
        var current = new OpenMeteoCurrentWeatherDto(
                1797163200L,
                5.2,
                2.1,
                78,
                3.5);

        var response = new OpenMeteoWeatherResponse(current);
        var result = openMeteoMapper.toWeatherData(response, location);

        assertThat(result.location()).isEqualTo(location);
        assertThat(result.temperature()).isEqualTo(5.2);
        assertThat(result.feelsLike()).isEqualTo(2.1);
        assertThat(result.humidity()).isEqualTo(78);
        assertThat(result.windSpeed()).isEqualTo(3.5);
        assertThat(result.weatherSource()).isEqualTo(WeatherSource.OPEN_METEO);
        assertThat(result.observedAt()).isEqualTo(Instant.ofEpochSecond(1797163200L));
    }

    @Test
    @DisplayName("Тест должен отклонять неправильный ответ")
    void shouldRejectMissingWeatherResponse() {
        var response = new OpenMeteoWeatherResponse(null);

        assertThatThrownBy(() -> openMeteoMapper.toWeatherData(response, location))
                .isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    @DisplayName("Должен отклонить из-за отсутствующей температуры")
    void shouldRejectMissingTemperature() {
        var current = new OpenMeteoCurrentWeatherDto(1797163200L,
                null,
                2.1,
                78,
                3.5);

        var response = new OpenMeteoWeatherResponse(current);
        assertThatThrownBy(() -> openMeteoMapper.toWeatherData(response, location))
                .isInstanceOf(ProviderUnavailableException.class);
    }
}
