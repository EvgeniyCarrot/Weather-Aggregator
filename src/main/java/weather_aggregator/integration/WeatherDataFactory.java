package weather_aggregator.integration;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WeatherDataFactory {

    public static WeatherData create(
            Location location,
            Double temperature,
            Double feelsLike,
            Integer humidity,
            Double windSpeed,
            Long timestamp,
            WeatherSource source
    ) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        Objects.requireNonNull(
                source,
                "Weather source must not be null"
        );

        validateTemperature(temperature, source);
        validateFeelsLike(feelsLike, source);
        validateHumidity(humidity, source);
        validateWindSpeed(windSpeed, source);

        Instant observedAt = toInstant(timestamp, source);

        return new WeatherData(
                location,
                temperature,
                feelsLike,
                humidity,
                windSpeed,
                source,
                observedAt
        );
    }

    private static void validateTemperature(
            Double temperature,
            WeatherSource source
    ) {

        if (temperature == null
                || !Double.isFinite(temperature)) {

            throw invalidResponse(
                    source,
                    "Invalid temperature"
            );
        }
    }

    private static void validateFeelsLike(
            Double feelsLike,
            WeatherSource source
    ) {

        if (feelsLike == null
                || !Double.isFinite(feelsLike)) {

            throw invalidResponse(
                    source,
                    "Invalid feels-like temperature"
            );
        }
    }

    private static void validateHumidity(
            Integer humidity,
            WeatherSource source
    ) {

        if (humidity == null
                || humidity < 0
                || humidity > 100) {

            throw invalidResponse(
                    source,
                    "Invalid humidity"
            );
        }
    }

    private static void validateWindSpeed(
            Double windSpeed,
            WeatherSource source
    ) {

        if (windSpeed == null
                || !Double.isFinite(windSpeed)
                || windSpeed < 0) {

            throw invalidResponse(
                    source,
                    "Invalid wind speed"
            );
        }
    }

    private static Instant toInstant(
            Long timestamp,
            WeatherSource source
    ) {

        if (timestamp == null) {

            throw invalidResponse(
                    source,
                    "Missing timestamp"
            );
        }

        try {

            return Instant.ofEpochSecond(timestamp);

        } catch (DateTimeException e) {

            throw new WeatherProviderException(
                    source,
                    ProviderFailureType.INVALID_RESPONSE,
                    null,
                    "Invalid timestamp from " + source,
                    e
            );
        }
    }

    private static WeatherProviderException invalidResponse(
            WeatherSource source,
            String message
    ) {

        return new WeatherProviderException(
                source,
                ProviderFailureType.INVALID_RESPONSE,
                message + " from " + source
        );
    }
}