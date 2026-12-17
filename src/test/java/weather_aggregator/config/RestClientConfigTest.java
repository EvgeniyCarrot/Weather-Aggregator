package weather_aggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import weather_aggregator.config.http.RestClientFactory;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Тестирование регистрации HTTP-клиентов")
class RestClientConfigTest {

    private static final String OPENWEATHER_BASE_URL =
            "app.openweather.base-url=https://api.openweathermap.org";

    private static final String OPENWEATHER_API_KEY =
            "app.openweather.api-key=test-api-key";

    private static final String OPENWEATHER_CONNECT_TIMEOUT =
            "app.openweather.connect-timeout=2s";

    private static final String OPENWEATHER_READ_TIMEOUT =
            "app.openweather.read-timeout=3s";

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OpenMeteoProperties.class)
    static class OpenMeteoTestConfig {
    }

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withBean(
                            RestClient.Builder.class,
                            RestClient::builder
                    )
                    .withUserConfiguration(
                            OpenMeteoTestConfig.class,
                            RestClientFactory.class,
                            RestClientConfig.class,
                            OpenWeatherConfig.class
                    )
                    .withPropertyValues(
                            "weather.providers.open-meteo.weather-base-url=https://api.open-meteo.com",
                            "weather.providers.open-meteo.geocoding-base-url=https://geocoding-api.open-meteo.com",
                            "weather.providers.open-meteo.connect-timeout=2s",
                            "weather.providers.open-meteo.read-timeout=3s"
                    );

    @Test
    @DisplayName("Регистрация клиентов Open-Meteo")
    void shouldRegisterOpenMeteoClients() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=false"
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .hasBean("openMeteoWeatherRestClient");

                    assertThat(context)
                            .hasBean("openMeteoGeocodingRestClient");

                    assertThat(context)
                            .doesNotHaveBean("openWeatherRestClient");

                    assertThat(
                            context.getBeansOfType(RestClient.class)
                    ).hasSize(2);
                });
    }

    @Test
    @DisplayName("Регистрация резервного HTTP-клиента OpenWeather")
    void shouldRegisterOpenWeatherClientWhenEnabled() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        OPENWEATHER_BASE_URL,
                        OPENWEATHER_API_KEY,
                        OPENWEATHER_CONNECT_TIMEOUT,
                        OPENWEATHER_READ_TIMEOUT
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .hasBean("openMeteoWeatherRestClient");

                    assertThat(context)
                            .hasBean("openMeteoGeocodingRestClient");

                    assertThat(context)
                            .hasBean("openWeatherRestClient");

                    assertThat(context)
                            .hasSingleBean(
                                    OpenWeatherProperties.class
                            );

                    assertThat(
                            context.getBeansOfType(RestClient.class)
                    ).hasSize(3);
                });
    }

    @Test
    @DisplayName("Отсутствие OpenWeather при отсутствии настройки enabled")
    void shouldNotRegisterOpenWeatherWhenPropertyIsMissing() {

        contextRunner.run(context -> {

            assertThat(context).hasNotFailed();

            assertThat(context)
                    .doesNotHaveBean("openWeatherRestClient");

            assertThat(context)
                    .doesNotHaveBean(
                            OpenWeatherProperties.class
                    );

            assertThat(
                    context.getBeansOfType(RestClient.class)
            ).hasSize(2);
        });
    }

    @Test
    @DisplayName("Создание независимых экземпляров RestClient")
    void shouldRegisterIndependentClients() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        OPENWEATHER_BASE_URL,
                        OPENWEATHER_API_KEY,
                        OPENWEATHER_CONNECT_TIMEOUT,
                        OPENWEATHER_READ_TIMEOUT
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    RestClient weatherClient = context.getBean(
                            "openMeteoWeatherRestClient",
                            RestClient.class
                    );

                    RestClient geocodingClient = context.getBean(
                            "openMeteoGeocodingRestClient",
                            RestClient.class
                    );

                    RestClient openWeatherClient = context.getBean(
                            "openWeatherRestClient",
                            RestClient.class
                    );

                    assertThat(weatherClient)
                            .isNotSameAs(geocodingClient)
                            .isNotSameAs(openWeatherClient);

                    assertThat(geocodingClient)
                            .isNotSameAs(openWeatherClient);
                });
    }

    @Test
    @DisplayName("Ошибка запуска при включенном OpenWeather без API Key")
    void shouldFailWhenOpenWeatherApiKeyIsMissing() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        OPENWEATHER_BASE_URL,
                        "app.openweather.api-key=",
                        OPENWEATHER_CONNECT_TIMEOUT,
                        OPENWEATHER_READ_TIMEOUT
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "OpenWeather API key must be configured"
                            );
                });
    }
}