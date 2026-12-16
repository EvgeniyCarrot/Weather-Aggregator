package weather_aggregator.controller.mapper;

import org.springframework.stereotype.Component;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.model.WeatherData;

import java.util.Objects;

@Component
public class WeatherResponseMapper {

    public WeatherResponse toWeatherResponse(WeatherData weatherData) {

        Objects.requireNonNull(weatherData, "Weather data must mot be null");

        return new WeatherResponse(
                weatherData.location().city(),
                weatherData.location().country(),
                weatherData.temperature(),
                weatherData.feelsLike(),
                weatherData.humidity(),
                weatherData.windSpeed(),
                weatherData.weatherSource(),
                weatherData.observedAt()
        );
    }
}
