package weather_aggregator.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.controller.mapper.WeatherResponseMapper;
import weather_aggregator.service.WeatherService;
import weather_aggregator.validation.ValidCity;

@RestController
@RequestMapping(
        value = "/api/v1/weather",
        produces = MediaType.APPLICATION_JSON_VALUE
)
public class WeatherController {
    private final WeatherService weatherService;
    private final WeatherResponseMapper mapper;

    public WeatherController(WeatherService weatherService, WeatherResponseMapper mapper) {
        this.weatherService = weatherService;
        this.mapper = mapper;
    }

    @GetMapping
    public WeatherResponse getWeather(@RequestParam("city") @ValidCity String city) {
        var weatherData = weatherService.getWeatherData(city);
        return mapper.toWeatherResponse(weatherData);
    }
}