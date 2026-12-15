package weather_aggregator.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

@Validated
@ConfigurationProperties(
        prefix = "weather.providers.open-meteo"
)
public record OpenMeteoProperties(

        @NotNull
        URI weatherBaseUrl,

        @NotNull
        URI geocodingBaseUrl,

        @NotNull
        Duration connectTimeout,

        @NotNull
        Duration readTimeout
) {
}
