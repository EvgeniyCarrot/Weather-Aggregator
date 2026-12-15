package weather_aggregator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@EnabledIfEnvironmentVariable(
        named = "RUN_LIVE_API_TESTS",
        matches = "true"
)
public class OpenMeteoLiveTest {

    @Autowired
    private GeocodingProvider geocodingProvider;

    @Autowired
    private WeatherProvider weatherProvider;

    @Test
    void shouldRetrieveWeatherForBerlin() {

        var locations = geocodingProvider.search("Berlin");

        assertThat(locations).isNotEmpty();

        Location location = locations.stream()
                .filter(item -> "Germany".equals(item.country()))
                .findFirst()
                .orElseThrow();

        WeatherData weather =
                weatherProvider.getWeatherData(location);

        assertThat(weather).isNotNull();
        assertThat(weather.weatherSource())
                .isEqualTo(WeatherSource.OPEN_METEO);
        assertThat(weather.humidity()).isBetween(0, 100);
        assertThat(weather.windSpeed()).isNotNegative();
        assertThat(weather.observedAt()).isNotNull();

        System.out.println(weather);
    }
}
