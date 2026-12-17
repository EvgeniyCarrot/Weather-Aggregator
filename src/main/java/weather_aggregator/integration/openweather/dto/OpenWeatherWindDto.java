package weather_aggregator.integration.openweather.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenWeatherWindDto(
        Double speed
) {
}