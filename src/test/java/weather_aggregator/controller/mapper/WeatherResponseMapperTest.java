package weather_aggregator.controller.mapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.model.DataOrigin;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

public class WeatherResponseMapperTest {

    private final WeatherResponseMapper weatherResponseMapper = new WeatherResponseMapper();

    private static final Instant OBSERVED_AT =
            Instant.parse("2026-12-15T08:00:00Z");

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final CacheResult<WeatherData> WEATHER_DATA =
            new CacheResult<WeatherData>(
                    new WeatherData(
                            BERLIN,
                            5.2,
                            2.1,
                            78,
                            3.5,
                            WeatherSource.OPEN_METEO,
                            Instant.parse("2026-12-15T08:00:00Z")
                    ),
                    DataOrigin.PROVIDER
            );

    @Test
    @DisplayName("Тест проверяет корректную обработку всех полей")
    void shouldMapWeatherDataToWeatherResponse() {
        WeatherResponse weatherResponse = weatherResponseMapper.toWeatherResponse(WEATHER_DATA);

        assertThat(weatherResponse).isNotNull();
        assertThat(weatherResponse.city()).isEqualTo("Berlin");
        assertThat(weatherResponse.country()).isEqualTo("Germany");
        assertThat(weatherResponse.temperature()).isEqualTo(5.2);
        assertThat(weatherResponse.feelsLike()).isEqualTo(2.1);
        assertThat(weatherResponse.humidity()).isEqualTo(78);
        assertThat(weatherResponse.windSpeed()).isEqualTo(3.5);
        assertThat(weatherResponse.provider()).isEqualTo(WeatherSource.OPEN_METEO);
        assertThat(weatherResponse.observedAt()).isEqualTo(OBSERVED_AT);
    }

    @Test
    @DisplayName("Тест проверяет, что null не обрабатывается")
    void shouldRejectNullWeatherResponse() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        weatherResponseMapper.toWeatherResponse(null))
                .withMessage("Weather data must not be null");
    }

    @Test
    @DisplayName("Тест проверяет корректность передачи нулевых и отрицательных значений")
    void shouldPreserveZeroAndNegativeWeatherValues() {
        CacheResult<WeatherData> weatherData = new CacheResult<WeatherData>(
                new WeatherData(
                    BERLIN,
                    -10.0,
                    -15.0,
                    80,
                    0.0,
                    WeatherSource.OPEN_METEO,
                    OBSERVED_AT
                ),
                DataOrigin.STALE_CACHE
        );

        var response = weatherResponseMapper.toWeatherResponse(weatherData);
        assertThat(response.temperature()).isEqualTo(-10.0);
        assertThat(response.feelsLike()).isEqualTo(-15.0);
        assertThat(response.windSpeed()).isZero();
    }
}
