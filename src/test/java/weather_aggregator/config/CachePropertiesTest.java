package weather_aggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import weather_aggregator.IntegrationTest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class CachePropertiesTest {

    @Autowired
    private CacheProperties properties;

    @Test
    @DisplayName("Проверка параметров кэширования погоды")
    void shouldLoadWeatherCacheProperties() {

        assertThat(properties.weather().softTtl())
                .isEqualTo(Duration.ofMinutes(10));

        assertThat(properties.weather().hardTtl())
                .isEqualTo(Duration.ofHours(24));
    }

    @Test
    @DisplayName("Проверка параметров кэширования геокодирования")
    void shouldLoadGeocodingCacheProperties() {

        assertThat(properties.geocoding().softTtl())
                .isEqualTo(Duration.ofHours(24));

        assertThat(properties.geocoding().hardTtl())
                .isEqualTo(Duration.ofDays(7));
    }
}
