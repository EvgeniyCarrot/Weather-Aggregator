package weather_aggregator.cache.key;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import weather_aggregator.model.Location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CacheKeyFactoryTest {

    private final CacheKeyFactory factory =
            new CacheKeyFactory();

    @ParameterizedTest
    @ValueSource(strings = {
            "Berlin",
            "BERLIN",
            "berlin",
            "  Berlin  "
    })
    @DisplayName("Нормализация названия города")
    void shouldNormalizeCityName(String city) {

        String key = factory.geocoding(city);

        assertThat(key).isEqualTo(
                "weather-aggregator:v1:geocoding:berlin"
        );
    }

    @Test
    @DisplayName("Формирование ключа погоды по координатам")
    void shouldCreateWeatherKey() {

        Location location = new Location(
                "Berlin",
                "Germany",
                52.52437,
                13.41053
        );

        String key = factory.weather(location);

        assertThat(key).isEqualTo(
                "weather-aggregator:v1:weather:52.52437:13.41053"
        );
    }

    @Test
    @DisplayName("Разные координаты формируют разные ключи")
    void shouldCreateDifferentKeysForDifferentLocations() {

        Location first = new Location(
                "Berlin",
                "Germany",
                52.52437,
                13.41053
        );

        Location second = new Location(
                "Berlin",
                "United States",
                44.4687,
                -71.1851
        );

        assertThat(factory.weather(first))
                .isNotEqualTo(factory.weather(second));
    }

    @Test
    @DisplayName("Запрет формирования ключа для пустой строки")
    void shouldRejectBlankCity() {

        assertThatThrownBy(() -> factory.geocoding("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
