package weather_aggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Тестирование конфигурации OpenWeather")
class OpenWeatherPropertiesTest {

    private static final String BASE_URL =
            "https://api.openweathermap.org";

    private static final String TEST_API_KEY =
            "test-api-key";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            OpenWeatherConfig.class
                    );

    @Test
    @DisplayName("Отключенный OpenWeather не регистрирует бин")
    void shouldNotRegisterPropertiesWhenDisabled() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=false"
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .doesNotHaveBean(
                                    OpenWeatherProperties.class
                            );
                });
    }

    @Test
    @DisplayName("При отсутствии enabled интеграция отключена")
    void shouldNotRegisterPropertiesWhenEnabledIsMissing() {

        contextRunner.run(context -> {

            assertThat(context).hasNotFailed();

            assertThat(context)
                    .doesNotHaveBean(
                            OpenWeatherProperties.class
                    );
        });
    }

    @Test
    @DisplayName("Корректные настройки регистрируются в контексте")
    void shouldBindOpenWeatherProperties() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + BASE_URL,
                        "app.openweather.api-key=" + TEST_API_KEY,
                        "app.openweather.connect-timeout=2s",
                        "app.openweather.read-timeout=3s"
                )
                .run(context -> {

                    assertThat(context).hasNotFailed();

                    assertThat(context)
                            .hasSingleBean(
                                    OpenWeatherProperties.class
                            );

                    OpenWeatherProperties properties =
                            context.getBean(
                                    OpenWeatherProperties.class
                            );

                    assertThat(properties.getBaseUrl())
                            .isEqualTo(URI.create(BASE_URL));

                    assertThat(properties.getApiKey())
                            .isEqualTo(TEST_API_KEY);

                    assertThat(properties.getConnectTimeout())
                            .isEqualTo(Duration.ofSeconds(2));

                    assertThat(properties.getReadTimeout())
                            .isEqualTo(Duration.ofSeconds(3));
                });
    }

    @Test
    @DisplayName("Отсутствующий API Key препятствует запуску интеграции")
    void shouldFailWhenApiKeyIsMissing() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + BASE_URL,
                        "app.openweather.connect-timeout=2s",
                        "app.openweather.read-timeout=3s"
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "OpenWeather API key must be configured"
                            );
                });
    }

    @Test
    @DisplayName("Пустой API Key препятствует запуску интеграции")
    void shouldFailWhenApiKeyIsEmpty() {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + BASE_URL,
                        "app.openweather.api-key=",
                        "app.openweather.connect-timeout=2s",
                        "app.openweather.read-timeout=3s"
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "OpenWeather API key must be configured"
                            );
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0s",
            "-1s",
            "-5s"
    })
    @DisplayName("Отклонение некорректного таймаута соединения")
    void shouldRejectInvalidConnectTimeout(String timeout) {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + BASE_URL,
                        "app.openweather.api-key=" + TEST_API_KEY,
                        "app.openweather.connect-timeout=" + timeout,
                        "app.openweather.read-timeout=3s"
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "Connect timeout must be positive"
                            );
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0s",
            "-1s",
            "-5s"
    })
    @DisplayName("Отклонение некорректного таймаута чтения")
    void shouldRejectInvalidReadTimeout(String timeout) {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + BASE_URL,
                        "app.openweather.api-key=" + TEST_API_KEY,
                        "app.openweather.connect-timeout=2s",
                        "app.openweather.read-timeout=" + timeout
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "Read timeout must be positive"
                            );
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://api.openweathermap.org",
            "ftp://api.openweathermap.org",
            "api.openweathermap.org"
    })
    @DisplayName("Отклонение некорректного базового URL")
    void shouldRejectInvalidBaseUrl(String baseUrl) {

        contextRunner
                .withPropertyValues(
                        "app.openweather.enabled=true",
                        "app.openweather.base-url=" + baseUrl,
                        "app.openweather.api-key=" + TEST_API_KEY,
                        "app.openweather.connect-timeout=2s",
                        "app.openweather.read-timeout=3s"
                )
                .run(context -> {

                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(
                                    "OpenWeather base URL must be a valid HTTPS URL"
                            );
                });
    }
}