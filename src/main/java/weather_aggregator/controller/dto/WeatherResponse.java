package weather_aggregator.controller.dto;

import weather_aggregator.model.WeatherSource;

import java.time.Instant;

public record WeatherResponse(
        String city,
        String country,
        double temperature,
        double feelsLike,
        int humidity,
        double windSpeed,
        WeatherSource provider,
        Instant observedAt,
        CacheInfoResponse cache
) {
}
