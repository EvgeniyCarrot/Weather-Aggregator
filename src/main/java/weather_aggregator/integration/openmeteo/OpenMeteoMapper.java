package weather_aggregator.integration.openmeteo;

import org.springframework.stereotype.Component;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoCurrentWeatherDto;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

@Component
public class OpenMeteoMapper {

    public WeatherData toWeatherData(OpenMeteoWeatherResponse currentWeatherResponse,
                                     Location location) {
        if (currentWeatherResponse == null || currentWeatherResponse.openMeteoCurrentWeatherDto() == null) {
            throw new ProviderUnavailableException("Current Open-Meteo response is missing");
        }

        OpenMeteoCurrentWeatherDto currentWeatherDto = currentWeatherResponse.openMeteoCurrentWeatherDto();

        validate(currentWeatherDto);

        return new WeatherData(location,
                currentWeatherDto.temperature(),
                currentWeatherDto.feelsLike(),
                currentWeatherDto.humidity(),
                currentWeatherDto.windSpeed(),
                WeatherSource.OPEN_METEO,
                Instant.ofEpochSecond(currentWeatherDto.time()));
    }

    private void validate(OpenMeteoCurrentWeatherDto current) {

        if (current.time() == null ||
                current.temperature() == null ||
                !Double.isFinite(current.temperature()) ||
                current.feelsLike() == null ||
                !Double.isFinite(current.feelsLike()) ||
                current.humidity() == null ||
                !Double.isFinite(current.humidity()) ||
                current.humidity() > 100 ||
                current.humidity() < 0 ||
                current.windSpeed() == null ||
                !Double.isFinite(current.windSpeed()) ||
                current.windSpeed() < 0) {
            throw new ProviderUnavailableException("Invalid Open-Meteo weather data");
        }
    }
}
