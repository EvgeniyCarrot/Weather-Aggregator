package weather_aggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import weather_aggregator.IntegrationTest;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
public class OpenMeteoPropertiesTest {
    @Autowired
    private OpenMeteoProperties openMeteoProperties;

    @Test
    @DisplayName("Тестирование кастомных настроек проекта")
    void testOpenMeteoProperties() {

        assertThat(
                openMeteoProperties.weatherBaseUrl()
        ).isEqualTo(URI.create("https://api.open-meteo.com"));

        assertThat(
                openMeteoProperties.geocodingBaseUrl()
        ).isEqualTo(URI.create("https://geocoding-api.open-meteo.com"));

        assertThat(
                openMeteoProperties.connectTimeout()
        ).isEqualTo(Duration.ofSeconds(1));

        assertThat(
                openMeteoProperties.readTimeout()
        ).isEqualTo(Duration.ofSeconds(2));
    }
}
