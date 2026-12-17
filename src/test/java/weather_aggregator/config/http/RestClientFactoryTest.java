package weather_aggregator.config.http;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("Тестирование фабрики HTTP-клиентов")
class RestClientFactoryTest {

    private static final URI BASE_URL =
            URI.create("https://api.openweathermap.org");

    private static final Duration CONNECT_TIMEOUT =
            Duration.ofSeconds(2);

    private static final Duration READ_TIMEOUT =
            Duration.ofSeconds(3);

    private RestClientFactory factory;

    @BeforeEach
    void setUp() {

        factory = new RestClientFactory(
                RestClient.builder()
        );
    }

    @Test
    @DisplayName("Успешное создание HTTP-клиента")
    void shouldCreateRestClient() {

        RestClient client = factory.create(
                BASE_URL,
                CONNECT_TIMEOUT,
                READ_TIMEOUT
        );

        assertThat(client).isNotNull();
    }

    @Test
    @DisplayName("Создание независимых экземпляров HTTP-клиентов")
    void shouldCreateDifferentRestClients() {

        RestClient first = factory.create(
                BASE_URL,
                CONNECT_TIMEOUT,
                READ_TIMEOUT
        );

        RestClient second = factory.create(
                BASE_URL,
                CONNECT_TIMEOUT,
                READ_TIMEOUT
        );

        assertThat(first).isNotSameAs(second);
    }

    @Test
    @DisplayName("Проверка корректности базового URL")
    void shouldUseConfiguredBaseUrl() {

        RestClient client = factory.create(
                BASE_URL,
                CONNECT_TIMEOUT,
                READ_TIMEOUT
        );

        RestClient.Builder builder = client.mutate();

        MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder)
                        .build();

        RestClient testClient = builder.build();

        server.expect(
                requestTo(
                        "https://api.openweathermap.org/data/2.5/weather"
                )
        ).andRespond(
                withSuccess("{}", MediaType.APPLICATION_JSON)
        );

        String response = testClient.get()
                .uri("/data/2.5/weather")
                .retrieve()
                .body(String.class);

        assertThat(response).isEqualTo("{}");

        server.verify();
    }

    @Test
    @DisplayName("Проверка отсутствия изменений исходного builder")
    void shouldNotModifyOriginalBuilder() {

        RestClient.Builder originalBuilder =
                RestClient.builder()
                        .baseUrl("https://original.example");

        RestClientFactory localFactory =
                new RestClientFactory(originalBuilder);

        localFactory.create(
                BASE_URL,
                CONNECT_TIMEOUT,
                READ_TIMEOUT
        );

        MockRestServiceServer server =
                MockRestServiceServer.bindTo(originalBuilder)
                        .build();

        server.expect(
                requestTo("https://original.example/test")
        ).andRespond(
                withSuccess("OK", MediaType.TEXT_PLAIN)
        );

        String response = originalBuilder
                .build()
                .get()
                .uri("/test")
                .retrieve()
                .body(String.class);

        assertThat(response).isEqualTo("OK");

        server.verify();
    }

    @Test
    @DisplayName("Запрет создания клиента без базового URL")
    void shouldRejectNullBaseUrl() {

        assertThatNullPointerException()
                .isThrownBy(() ->
                        factory.create(
                                null,
                                CONNECT_TIMEOUT,
                                READ_TIMEOUT
                        )
                )
                .withMessage("Base URL must not be null");
    }

    @Test
    @DisplayName("Запрет отсутствующего таймаута соединения")
    void shouldRejectNullConnectTimeout() {

        assertThatNullPointerException()
                .isThrownBy(() ->
                        factory.create(
                                BASE_URL,
                                null,
                                READ_TIMEOUT
                        )
                )
                .withMessage("Connect timeout must not be null");
    }

    @Test
    @DisplayName("Запрет отсутствующего таймаута чтения")
    void shouldRejectNullReadTimeout() {

        assertThatNullPointerException()
                .isThrownBy(() ->
                        factory.create(
                                BASE_URL,
                                CONNECT_TIMEOUT,
                                null
                        )
                )
                .withMessage("Read timeout must not be null");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -10})
    @DisplayName("Отклонение некорректного таймаута соединения")
    void shouldRejectInvalidConnectTimeout(long seconds) {

        assertThatThrownBy(() ->
                factory.create(
                        BASE_URL,
                        Duration.ofSeconds(seconds),
                        READ_TIMEOUT
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Connect timeout must be positive");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -10})
    @DisplayName("Отклонение некорректного таймаута чтения")
    void shouldRejectInvalidReadTimeout(long seconds) {

        assertThatThrownBy(() ->
                factory.create(
                        BASE_URL,
                        CONNECT_TIMEOUT,
                        Duration.ofSeconds(seconds)
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Read timeout must be positive");
    }
}