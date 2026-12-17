package weather_aggregator.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

@Schema(
        name = "WeatherResponse",
        description = "Current weather information for the requested city"
)
public record WeatherResponse(

        @Schema(
                description = "Resolved city name",
                example = "Berlin",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        String city,

        @Schema(
                description = "Country where the city is located",
                example = "Germany"
        )
        String country,

        @Schema(
                description = "Current air temperature in degrees Celsius",
                example = "5.2",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        double temperature,

        @Schema(
                description = "Apparent temperature in degrees Celsius",
                example = "2.1",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        double feelsLike,

        @Schema(
                description = "Relative air humidity in percent",
                example = "78",
                minimum = "0",
                maximum = "100",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        int humidity,

        @Schema(
                description = "Wind speed in meters per second",
                example = "3.5",
                minimum = "0",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        double windSpeed,

        @Schema(
                description = """
                        Weather provider that originally supplied
                        the weather data, including cached responses.
                        """,
                example = "OPEN_METEO",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        WeatherSource provider,

        @Schema(
                description = "Weather observation timestamp in UTC",
                example = "2026-12-15T08:00:00Z",
                type = "string",
                format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        Instant observedAt,

        @Schema(
                description = """
                        Information about the origin and freshness
                        of the returned weather data.
                        """,
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        CacheInfoResponse cache

) {
}
