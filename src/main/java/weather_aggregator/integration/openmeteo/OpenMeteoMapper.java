package weather_aggregator.integration.openmeteo;

import org.springframework.stereotype.Component;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherDataFactory;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

@Component
public class OpenMeteoMapper {

    public WeatherData toWeatherData(
            OpenMeteoWeatherResponse response,
            Location location
    ) {

        if (response == null
                || response.openMeteoCurrentWeatherDto() == null) {

            throw new WeatherProviderException(
                    WeatherSource.OPEN_METEO,
                    ProviderFailureType.INVALID_RESPONSE,
                    "Current Open-Meteo response is missing"
            );
        }

        var current = response.openMeteoCurrentWeatherDto();

        return WeatherDataFactory.create(
                location,
                current.temperature(),
                current.feelsLike(),
                current.humidity(),
                current.windSpeed(),
                current.time(),
                WeatherSource.OPEN_METEO
        );
    }
}