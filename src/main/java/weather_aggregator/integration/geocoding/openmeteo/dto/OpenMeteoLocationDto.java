package weather_aggregator.integration.geocoding.openmeteo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoLocationDto(
        String name,
        String country,
        Double latitude,
        Double longitude
) {
}
