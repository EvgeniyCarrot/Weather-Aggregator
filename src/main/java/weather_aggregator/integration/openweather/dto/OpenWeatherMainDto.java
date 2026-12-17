package weather_aggregator.integration.openweather.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenWeatherMainDto(
        @JsonProperty("temp")
        Double temperature,
        @JsonProperty("feels_like")
        Double feelsLike,
        Integer humidity
) {
}