package weather_aggregator.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
public class RestClientConfig {

    @Bean
    public RestClient openMeteoWeatherRestClient(RestClient.Builder builder,
                                                 OpenMeteoProperties openMeteoProperties) {
        return createRestClient(builder, openMeteoProperties.weatherBaseUrl(), openMeteoProperties);
    }

    @Bean
    public RestClient openMeteoGeocodingRestClient(RestClient.Builder builder,
                                                   OpenMeteoProperties openMeteoProperties) {
        return createRestClient(builder, openMeteoProperties.geocodingBaseUrl(), openMeteoProperties);
    }

    private RestClient createRestClient(RestClient.Builder builder,
                                        @NotNull URI uri,
                                        OpenMeteoProperties openMeteoProperties) {
        var httpClient = HttpClient
                .newBuilder()
                .connectTimeout(openMeteoProperties.connectTimeout())
                .build();

        var requestFactory = new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(openMeteoProperties.readTimeout());

        return builder.baseUrl(uri.toString()).requestFactory(requestFactory).build();
    }
}
