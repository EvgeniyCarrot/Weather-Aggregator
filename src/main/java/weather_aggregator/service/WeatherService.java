package weather_aggregator.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import weather_aggregator.cache.CacheAsideExecutor;
import weather_aggregator.cache.WeatherCache;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

@Service
@RequiredArgsConstructor
public class WeatherService {

    private final GeocodingService geocodingService;
    private final WeatherProvider weatherProvider;
    private final WeatherCache weatherCache;
    private final CacheAsideExecutor cacheAsideExecutor;
    private final CacheProperties cacheProperties;

    public CacheResult<WeatherData> getWeatherData(String city) {

        Location location = geocodingService.resolveLocation(city);

        return loadWeather(location);
    }

    private CacheResult<WeatherData> loadWeather(
            Location location
    ) {

        return cacheAsideExecutor.execute(

                cacheProperties.weather(),

                () -> weatherCache.find(location),

                () -> weatherProvider.getWeatherData(location),

                weatherData -> weatherCache.save(
                        location,
                        weatherData
                )
        );
    }
}
