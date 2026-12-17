package weather_aggregator.integration.openmeteo;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.error.ProviderErrorClassifier;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.util.Objects;

@Component
@Order(10)
public class OpenMeteoClient implements WeatherProvider {

    private static final String WEATHER_PATH = "/v1/forecast";

    private static final String CURRENT_PARAMETERS =
            "temperature_2m,apparent_temperature,"
                    + "relative_humidity_2m,wind_speed_10m";

    private final RestClient restClient;
    private final OpenMeteoMapper mapper;

    public OpenMeteoClient(
            @Qualifier("openMeteoWeatherRestClient") RestClient restClient,
            OpenMeteoMapper mapper
    ) {
        this.restClient = restClient;
        this.mapper = mapper;
    }

    @Override
    public WeatherData getWeatherData(Location location) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        OpenMeteoWeatherResponse response;

        try {

            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(WEATHER_PATH)
                            .queryParam("latitude", location.latitude())
                            .queryParam("longitude", location.longitude())
                            .queryParam("current", CURRENT_PARAMETERS)
                            .queryParam("wind_speed_unit", "ms")
                            .queryParam("temperature_unit", "celsius")
                            .queryParam("timeformat", "unixtime")
                            .queryParam("timezone", "GMT")
                            .build())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(OpenMeteoWeatherResponse.class);

        } catch (RestClientException e) {

            throw ProviderErrorClassifier.classify(
                    getWeatherSource(),
                    e
            );
        }

        return mapper.toWeatherData(response, location);
    }

    @Override
    public WeatherSource getWeatherSource() {
        return WeatherSource.OPEN_METEO;
    }
}