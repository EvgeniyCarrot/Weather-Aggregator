package weather_aggregator.integration.resolver;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;
import weather_aggregator.config.OpenWeatherProperties;
import weather_aggregator.config.WeatherCircuitBreakerConfiguration;
import weather_aggregator.integration.WeatherGateway;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.openmeteo.OpenMeteoClient;
import weather_aggregator.integration.openmeteo.OpenMeteoMapper;
import weather_aggregator.integration.openweather.OpenWeatherClient;
import weather_aggregator.integration.openweather.OpenWeatherMapper;
import weather_aggregator.integration.resilience.WeatherCircuitBreakerExecutor;
import weather_aggregator.integration.resilience.WeatherCircuitBreakers;
import weather_aggregator.model.WeatherSource;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherProviderResolverContextTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            WeatherCircuitBreakerConfiguration.class,
                            WeatherCircuitBreakers.class,
                            WeatherCircuitBreakerExecutor.class,
                            WeatherProviderResolver.class,
                            OpenWeatherClient.class,
                            OpenMeteoClient.class,
                            OpenWeatherMapper.class,
                            OpenMeteoMapper.class
                    )
                    .withPropertyValues(
                            "app.circuit-breaker.sliding-window-size=10",
                            "app.circuit-breaker.minimum-number-of-calls=5",
                            "app.circuit-breaker.failure-rate-threshold=50",
                            "app.circuit-breaker.wait-duration-in-open-state=30s",
                            "app.circuit-breaker.permitted-number-of-calls-in-half-open-state=3"
                    )
                    .withBean(
                            "openMeteoWeatherRestClient",
                            RestClient.class,
                            () -> RestClient.builder()
                                    .baseUrl("https://api.open-meteo.com")
                                    .build()
                    );

    @Test
    @DisplayName("Регистрация единственного поставщика")
    void shouldRegisterOnlyPrimaryProvider() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=false"
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .hasSingleBean(WeatherGateway.class);

                    assertThat(context)
                            .hasSingleBean(WeatherProvider.class);

                    assertThat(context)
                            .hasSingleBean(OpenMeteoClient.class);

                    assertThat(context)
                            .doesNotHaveBean(OpenWeatherClient.class);

                    assertThat(context.getBean(WeatherProvider.class)
                            .getWeatherSource())
                            .isEqualTo(WeatherSource.OPEN_METEO);
                });
    }

    @Test
    @DisplayName("Соблюдение приоритета Open-Meteo перед OpenWeather")
    void shouldOrderWeatherProviders() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true"
                )
                .withBean(
                        "openWeatherRestClient",
                        RestClient.class,
                        () -> RestClient.builder()
                                .baseUrl("https://api.openweathermap.org")
                                .build()
                )
                .withBean(
                        OpenWeatherProperties.class,
                        () -> {

                            var properties = new OpenWeatherProperties();

                            properties.setApiKey("test-api-key");

                            return properties;
                        }
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .hasSingleBean(WeatherGateway.class);

                    assertThat(context)
                            .hasSingleBean(WeatherProviderResolver.class);

                    var providers = context
                            .getBeanProvider(WeatherProvider.class)
                            .orderedStream()
                            .toList();

                    assertThat(providers)
                            .hasSize(2)
                            .extracting(WeatherProvider::getWeatherSource)
                            .containsExactly(
                                    WeatherSource.OPEN_METEO,
                                    WeatherSource.OPEN_WEATHER
                            );
                });
    }
}