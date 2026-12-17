package weather_aggregator.integration.openweather;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(
        named = "RUN_OPENWEATHER_LIVE_TESTS",
        matches = "true"
)
@SpringBootTest(properties = {
        "app.openweather.enabled=true",
        "app.openweather.base-url=https://api.openweathermap.org",
        "app.openweather.api-key=${OPENWEATHER_API_KEY:}",
        "app.openweather.connect-timeout=5s",
        "app.openweather.read-timeout=10s"
})
@ActiveProfiles("test")
class OpenWeatherLiveTest {

    @Autowired
    private OpenWeatherClient client;

    @Test
    @DisplayName("Получение реальной погоды для Берлина от OpenWeather")
    void shouldRetrieveCurrentWeatherForBerlin() {

        var berlin = new Location(
                "Berlin",
                "Germany",
                52.52437,
                13.41053
        );

        var weather = client.getWeatherData(berlin);

        assertThat(weather.location())
                .isEqualTo(berlin);

        assertThat(weather.weatherSource())
                .isEqualTo(WeatherSource.OPEN_WEATHER);

        assertThat(Double.isFinite(weather.temperature()))
                .isTrue();

        assertThat(Double.isFinite(weather.feelsLike()))
                .isTrue();

        assertThat(weather.humidity())
                .isBetween(0, 100);

        assertThat(Double.isFinite(weather.windSpeed()))
                .isTrue();

        assertThat(weather.windSpeed())
                .isNotNegative();

        assertThat(weather.observedAt())
                .isAfter(
                        Instant.parse("2020-01-01T00:00:00Z")
                );
    }
}
