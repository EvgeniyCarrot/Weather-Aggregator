package weather_aggregator.controller.mapper;

import org.springframework.stereotype.Component;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.controller.dto.CacheInfoResponse;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.model.WeatherData;

import java.util.Objects;

@Component
public class WeatherResponseMapper {

    public WeatherResponse toWeatherResponse(CacheResult<WeatherData> result) {

        Objects.requireNonNull(result, "Weather data must not be null");

        WeatherData weatherData = result.data();
        CacheInfoResponse cache = CacheInfoResponse.from(result);

        return new WeatherResponse(
                weatherData.location().city(),
                weatherData.location().country(),
                weatherData.temperature(),
                weatherData.feelsLike(),
                weatherData.humidity(),
                weatherData.windSpeed(),
                weatherData.weatherSource(),
                weatherData.observedAt(),
                cache
        );
    }
}
