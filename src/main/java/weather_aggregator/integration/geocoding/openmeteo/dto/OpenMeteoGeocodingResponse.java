package weather_aggregator.integration.geocoding.openmeteo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoGeocodingResponse(
        @JsonProperty("results")
        List<OpenMeteoLocationDto> locations
) {
}
