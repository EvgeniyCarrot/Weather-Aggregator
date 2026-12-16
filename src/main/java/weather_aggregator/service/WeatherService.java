package weather_aggregator.service;

import org.springframework.stereotype.Service;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.WeatherData;

@Service
public class WeatherService {

    private final GeocodingService geocodingService;
    private final WeatherProvider weatherProvider;

    public WeatherService(GeocodingService geocodingService, WeatherProvider weatherProvider) {
        this.geocodingService = geocodingService;
        this.weatherProvider = weatherProvider;
    }

    public WeatherData getWeatherData(String city) {

        var location = geocodingService.resolveLocation(city);

        return weatherProvider.getWeatherData(location);
    }
}
