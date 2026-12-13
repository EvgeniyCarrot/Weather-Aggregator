package weather_aggregator.model;

import java.time.Instant;

public record WeatherData( //
        Location location,
        double temperature, //Градусы Цельсия
        double feelsLike, // Градусы Цельсия
        int humidity, //влажность в %
        double windSpeed, //М/с
        WeatherSource weatherSource,
        Instant observedAt //UTC
) {
}
