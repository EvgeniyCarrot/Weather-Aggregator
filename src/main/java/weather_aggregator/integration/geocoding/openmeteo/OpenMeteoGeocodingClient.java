package weather_aggregator.integration.geocoding.openmeteo;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.integration.geocoding.openmeteo.dto.OpenMeteoGeocodingResponse;
import weather_aggregator.model.Location;

import java.util.List;

@Component
public class OpenMeteoGeocodingClient implements GeocodingProvider {

    private final RestClient restClient;
    private final OpenMeteoGeocodingMapper geoMapper;

    public OpenMeteoGeocodingClient(@Qualifier(value = "openMeteoGeocodingRestClient") RestClient restClient,
                                    OpenMeteoGeocodingMapper  geoMapper) {
        this.restClient = restClient;
        this.geoMapper = geoMapper;
    }

    @Override
    public List<Location> search(String city) {

        OpenMeteoGeocodingResponse response;

        try {
            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/search")
                            .queryParam("name", "{city}")
                            .queryParam("count", 5)
                            .queryParam("language", "en")
                            .queryParam("format", "json")
                            .build(city))
                    .retrieve()
                    .body(OpenMeteoGeocodingResponse.class);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Open-Meteo Geocoding request failed", e);
        }

        if (response == null) {
            throw new ProviderUnavailableException("Empty Open-Meteo Geocoding response");
        }

        if (response.locations() == null) {
            return List.of();
        }

        return response.locations()
                .stream()
                .map(geoMapper::toLocation)
                .toList();
    }
}
