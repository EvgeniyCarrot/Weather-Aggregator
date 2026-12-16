package weather_aggregator.cache.key;

import org.springframework.stereotype.Component;
import weather_aggregator.model.Location;

import java.util.Locale;
import java.util.Objects;

@Component
public class CacheKeyFactory {
    private static final String PREFIX =
            "weather-aggregator:v1";

    private static final String WEATHER_PREFIX =
            PREFIX + ":weather:";

    private static final String GEOCODING_PREFIX =
            PREFIX + ":geocoding:";

    public String weather(Location location) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        return WEATHER_PREFIX
                + location.latitude()
                + ":"
                + location.longitude();
    }

    public String geocoding(String city) {

        Objects.requireNonNull(
                city,
                "City must not be null"
        );

        String normalizedCity = city.strip()
                .toLowerCase(Locale.ROOT);

        if (normalizedCity.isBlank()) {
            throw new IllegalArgumentException(
                    "City must not be blank"
            );
        }

        return GEOCODING_PREFIX + normalizedCity;
    }
}
