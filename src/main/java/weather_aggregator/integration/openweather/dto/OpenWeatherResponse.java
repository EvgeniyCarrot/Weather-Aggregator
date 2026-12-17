package weather_aggregator.integration.openweather.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenWeatherResponse(
        OpenWeatherMainDto main,
        OpenWeatherWindDto wind,
        @JsonProperty("dt")
        Long timestamp
) {
}