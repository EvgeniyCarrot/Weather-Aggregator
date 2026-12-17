package weather_aggregator.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    private static final String API_TITLE =
            "Weather Aggregator API";

    private static final String API_VERSION =
            "1.0.0";

    private static final String API_DESCRIPTION = """
            REST API for retrieving current weather data
            from external weather providers.

            ## Features

            - Current weather information by city name
            - Geographic location resolution
            - Redis-based caching
            - Automatic weather provider fallback
            - Circuit Breaker protection
            - Stale data recovery during provider outages

            ## Weather providers

            - Open-Meteo — primary weather provider
            - OpenWeather — fallback weather provider

            ## Data origins

            - PROVIDER — data retrieved from a weather provider
            - CACHE — fresh data retrieved from Redis
            - STALE_CACHE — expired but usable cached data
              returned during provider outages

            ## Measurement units

            - Temperature — degrees Celsius
            - Wind speed — meters per second
            - Humidity — percent
            - Observation time — UTC
            """;

    @Bean
    public OpenAPI weatherOpenApi() {

        return new OpenAPI()
                .info(apiInfo())
                .addServersItem(applicationServer());
    }

    private Info apiInfo() {

        return new Info()
                .title(API_TITLE)
                .version(API_VERSION)
                .description(API_DESCRIPTION);
    }

    private Server applicationServer() {

        return new Server()
                .url("/")
                .description("Weather Aggregator Server");
    }
}