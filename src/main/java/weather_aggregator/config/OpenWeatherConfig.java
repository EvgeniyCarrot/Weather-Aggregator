package weather_aggregator.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties
@ConditionalOnProperty(
        prefix = "app.openweather",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false
)
public class OpenWeatherConfig {

    @Bean
    @Validated
    @ConfigurationProperties(prefix = "app.openweather")
    public OpenWeatherProperties openWeatherProperties() {

        return new OpenWeatherProperties();
    }
}