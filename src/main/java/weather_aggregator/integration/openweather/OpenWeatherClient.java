package weather_aggregator.integration.openweather;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import weather_aggregator.config.OpenWeatherProperties;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.error.ProviderErrorClassifier;
import weather_aggregator.integration.openweather.dto.OpenWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.util.Objects;

@Component
@Order(20)
@ConditionalOnProperty(
        prefix = "app.openweather",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false
)
public class OpenWeatherClient implements WeatherProvider {

    private static final String WEATHER_PATH =
            "/data/2.5/weather";

    private static final String UNITS = "metric";

    private final RestClient restClient;
    private final OpenWeatherMapper mapper;
    private final OpenWeatherProperties properties;

    public OpenWeatherClient(
            @Qualifier("openWeatherRestClient") RestClient restClient,
            OpenWeatherMapper mapper,
            OpenWeatherProperties properties
    ) {
        this.restClient = restClient;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Override
    public WeatherData getWeatherData(Location location) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        OpenWeatherResponse response;

        try {

            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(WEATHER_PATH)
                            .queryParam("lat", location.latitude())
                            .queryParam("lon", location.longitude())
                            .queryParam("units", UNITS)
                            .queryParam("appid", "{apiKey}")
                            .build(properties.getApiKey()))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(OpenWeatherResponse.class);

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
        return WeatherSource.OPEN_WEATHER;
    }
}