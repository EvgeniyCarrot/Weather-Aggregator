package weather_aggregator.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import weather_aggregator.config.http.RestClientFactory;

@Configuration(proxyBeanMethods = false)
public class RestClientConfig {

    @Bean
    public RestClient openMeteoWeatherRestClient(
            RestClientFactory factory,
            OpenMeteoProperties properties
    ) {

        return factory.create(
                properties.weatherBaseUrl(),
                properties.connectTimeout(),
                properties.readTimeout()
        );
    }

    @Bean
    public RestClient openMeteoGeocodingRestClient(
            RestClientFactory factory,
            OpenMeteoProperties properties
    ) {

        return factory.create(
                properties.geocodingBaseUrl(),
                properties.connectTimeout(),
                properties.readTimeout()
        );
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "app.openweather",
            name = "enabled",
            havingValue = "true",
            matchIfMissing = false
    )
    public RestClient openWeatherRestClient(
            RestClientFactory factory,
            OpenWeatherProperties properties
    ) {

        return factory.create(
                properties.getBaseUrl(),
                properties.getConnectTimeout(),
                properties.getReadTimeout()
        );
    }
}