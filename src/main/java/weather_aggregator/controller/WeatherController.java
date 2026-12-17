package weather_aggregator.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;
import weather_aggregator.controller.api.WeatherApi;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.controller.mapper.WeatherResponseMapper;
import weather_aggregator.service.WeatherService;

@RestController
@RequiredArgsConstructor
public class WeatherController implements WeatherApi {
    private final WeatherService weatherService;
    private final WeatherResponseMapper mapper;

    @Override
    public WeatherResponse getWeather(String city) {
        var weatherData = weatherService.getWeatherData(city);
        return mapper.toWeatherResponse(weatherData);
    }
}