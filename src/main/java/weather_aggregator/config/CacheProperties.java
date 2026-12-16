package weather_aggregator.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import weather_aggregator.cache.policy.CachePolicy;

@Validated
@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(

        @Valid
        @NotNull
        CachePolicy weather,

        @Valid
        @NotNull
        CachePolicy geocoding

) {
}
