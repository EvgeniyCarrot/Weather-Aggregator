package weather_aggregator.integration.openmeteo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoCurrentWeatherDto(
        @JsonProperty("time")
        Long time,

        @JsonProperty("temperature_2m")
        Double temperature,

        @JsonProperty("apparent_temperature")
        Double feelsLike,

        @JsonProperty("relative_humidity_2m")
        Integer humidity,

        @JsonProperty("wind_speed_10m")
        Double windSpeed
) {
}
