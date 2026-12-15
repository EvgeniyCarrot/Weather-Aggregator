package weather_aggregator.integration.openmeteo;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.openmeteo.dto.OpenMeteoWeatherResponse;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

@Component
public class OpenMeteoClient implements WeatherProvider {

    private static final String CURRENT_PARAMETERS = "temperature_2m,apparent_temperature," +
            "relative_humidity_2m,wind_speed_10m";

    private final RestClient restClient;
    private final OpenMeteoMapper openMeteoMapper;

    public OpenMeteoClient(@Qualifier("openMeteoWeatherRestClient") RestClient restClient,
                           OpenMeteoMapper openMeteoMapper) {
        this.restClient = restClient;
        this.openMeteoMapper = openMeteoMapper;
    }

    @Override
    public WeatherData getWeatherData(Location location) {

        OpenMeteoWeatherResponse weatherResponse;

        try {
            weatherResponse = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                        .path("/v1/forecast")
                        .queryParam("latitude", location.latitude())
                        .queryParam("longitude", location.longitude())
                        .queryParam("current", CURRENT_PARAMETERS)
                        .queryParam("wind_speed_unit", "ms")
                        .queryParam("temperature_unit", "celsius")
                        .queryParam("timeformat", "unixtime")
                        .queryParam("timezone", "GMT")
                        .build())
                    .retrieve()
                    .body(OpenMeteoWeatherResponse.class);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Open-Meteo weather request failed", e);
        }
        return openMeteoMapper.toWeatherData(weatherResponse, location);
    }

    @Override
    public WeatherSource getWeatherSource() {
        return WeatherSource.OPEN_METEO;
    }
}
