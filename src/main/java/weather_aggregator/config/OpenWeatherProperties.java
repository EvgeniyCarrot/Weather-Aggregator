package weather_aggregator.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.Getter;
import lombok.Setter;

import java.net.URI;
import java.time.Duration;

@Getter
@Setter
public class OpenWeatherProperties {

    @NotNull(message = "OpenWeather base URL must be configured")
    private URI baseUrl;

    @NotBlank(message = "OpenWeather API key must be configured")
    private String apiKey;

    @NotNull(message = "Connect timeout must be configured")
    private Duration connectTimeout;

    @NotNull(message = "Read timeout must be configured")
    private Duration readTimeout;

    @AssertTrue(message = "OpenWeather base URL must be a valid HTTPS URL")
    public boolean isBaseUrlValid() {

        return baseUrl == null
                || ("https".equalsIgnoreCase(baseUrl.getScheme())
                && baseUrl.getHost() != null
                && baseUrl.getUserInfo() == null
                && baseUrl.getQuery() == null
                && baseUrl.getFragment() == null);
    }

    @AssertTrue(message = "Connect timeout must be positive")
    public boolean isConnectTimeoutValid() {

        return connectTimeout == null
                || (!connectTimeout.isNegative()
                && !connectTimeout.isZero());
    }

    @AssertTrue(message = "Read timeout must be positive")
    public boolean isReadTimeoutValid() {

        return readTimeout == null
                || (!readTimeout.isNegative()
                && !readTimeout.isZero());
    }
}
