package weather_aggregator.integration.openweather;

import org.springframework.stereotype.Component;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherDataFactory;
import weather_aggregator.integration.openweather.dto.OpenWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

@Component
public class OpenWeatherMapper {

    public WeatherData toWeatherData(
            OpenWeatherResponse response,
            Location location
    ) {

        if (response == null
                || response.main() == null
                || response.wind() == null) {

            throw new WeatherProviderException(
                    WeatherSource.OPEN_WEATHER,
                    ProviderFailureType.INVALID_RESPONSE,
                    "Incomplete OpenWeather response"
            );
        }

        var main = response.main();
        var wind = response.wind();

        return WeatherDataFactory.create(
                location,
                main.temperature(),
                main.feelsLike(),
                main.humidity(),
                wind.speed(),
                response.timestamp(),
                WeatherSource.OPEN_WEATHER
        );
    }
}