package weather_aggregator.integration.openmeteo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoWeatherResponse(
        @JsonProperty("current")
        OpenMeteoCurrentWeatherDto openMeteoCurrentWeatherDto
) {
}
