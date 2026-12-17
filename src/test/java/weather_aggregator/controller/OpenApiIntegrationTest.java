package weather_aggregator.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import weather_aggregator.service.WeatherService;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Tag("integration")
class OpenApiIntegrationTest {

    private static final String DOCS = "/v3/api-docs";
    private static final String WEATHER = "$.paths['/api/v1/weather'].get";
    private static final String RESPONSES = WEATHER + ".responses";
    private static final String SCHEMAS = "$.components.schemas.";
    private static final String JSON = ".content['application/json']";
    private static final String PROBLEM = ".content['application/problem+json']";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private WeatherService weatherService;

    private ResultActions document() throws Exception {
        return mvc.perform(get(DOCS).accept(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON));
    }

    @Test
    @DisplayName("Спецификация содержит метаданные API и доступна без запроса погоды")
    void shouldExposeApiMetadata() throws Exception {
        document()
                .andExpect(jsonPath("$.openapi", startsWith("3.1.")))
                .andExpect(jsonPath("$.info.title").value("Weather Aggregator API"))
                .andExpect(jsonPath("$.info.version").value("1.0.0"))
                .andExpect(jsonPath("$.info.description").isNotEmpty())
                .andExpect(jsonPath("$.servers[*].url", hasItem("/")));

        verifyNoInteractions(weatherService);
    }

    @Test
    @DisplayName("Операция getWeather принимает обязательный query-параметр city")
    void shouldDocumentCityParameter() throws Exception {
        String city = WEATHER + ".parameters[?(@.name == 'city' && @.in == 'query')]";

        document()
                .andExpect(jsonPath(WEATHER + ".operationId").value("getWeather"))
                .andExpect(jsonPath(WEATHER + ".tags", hasItem("Weather")))
                .andExpect(jsonPath(city + ".required", contains(true)))
                .andExpect(jsonPath(city + ".schema.type", contains("string")))
                .andExpect(jsonPath(city + ".schema.minLength", contains(2)))
                .andExpect(jsonPath(city + ".schema.maxLength", contains(100)));
    }

    @Test
    @DisplayName("Успешный ответ ссылается на WeatherResponse, статус 406 документирован")
    void shouldDocumentSuccessAndNotAcceptable() throws Exception {
        document()
                .andExpect(jsonPath(RESPONSES + "['200']" + JSON + ".schema['$ref']")
                        .value("#/components/schemas/WeatherResponse"))
                .andExpect(jsonPath(RESPONSES + "['406'].description").isNotEmpty());
    }

    @ParameterizedTest(name = "HTTP {0} → application/problem+json")
    @ValueSource(ints = {400, 404, 500, 503})
    void shouldReferenceProblemSchema(int statusCode) throws Exception {
        String response = RESPONSES + "['" + statusCode + "']" + PROBLEM;
        document().andExpect(jsonPath(response + ".schema['$ref']")
                .value("#/components/schemas/ApiProblem"));
    }

    @Test
    @DisplayName("Модель погоды описывает единицы, ограничения и источники")
    void shouldDescribeWeatherAndCache() throws Exception {
        String weather = SCHEMAS + "WeatherResponse.properties.";
        String cache = SCHEMAS + "CacheInfoResponse.";

        document()
                .andExpect(jsonPath(weather + "city.type").value("string"))
                .andExpect(jsonPath(weather + "country.type").value("string"))
                .andExpect(jsonPath(weather + "temperature.type").value("number"))
                .andExpect(jsonPath(weather + "temperature.description", containsString("Celsius")))
                .andExpect(jsonPath(weather + "feelsLike.type").value("number"))
                .andExpect(jsonPath(weather + "humidity.minimum").value(0))
                .andExpect(jsonPath(weather + "humidity.maximum").value(100))
                .andExpect(jsonPath(weather + "windSpeed.minimum").value(0))
                .andExpect(jsonPath(weather + "observedAt.format").value("date-time"))
                .andExpect(jsonPath(weather + "provider.enum", hasItems("OPEN_METEO", "OPEN_WEATHER")))
                .andExpect(jsonPath(weather + "cache..['$ref']",
                        hasItem("#/components/schemas/CacheInfoResponse")))
                .andExpect(jsonPath(cache + "required", hasItems("origin", "cached", "stale")))
                .andExpect(jsonPath(cache + "properties.origin.enum",
                        hasItems("PROVIDER", "CACHE", "STALE_CACHE")))
                .andExpect(jsonPath(cache + "properties.cached.type").value("boolean"))
                .andExpect(jsonPath(cache + "properties.stale.type").value("boolean"));
    }

    @Test
    @DisplayName("ApiProblem содержит код ошибки и массив нарушений валидации")
    void shouldDescribeProblemAndValidationErrors() throws Exception {
        String problem = SCHEMAS + "ApiProblem.";
        String error = SCHEMAS + "ValidationError.properties.";

        document()
                .andExpect(jsonPath(problem + "required",
                        hasItems("status", "title", "detail", "instance", "errorCode")))
                .andExpect(jsonPath(problem + "properties.errors.type").value("array"))
                .andExpect(jsonPath(problem + "properties.errors.items['$ref']")
                        .value("#/components/schemas/ValidationError"))
                .andExpect(jsonPath(error + "parameter.type").value("string"))
                .andExpect(jsonPath(error + "message.type").value("string"));
    }

    @ParameterizedTest(name = "{0} → cached={1}, stale={2}")
    @CsvSource({
            "PROVIDER,    false, false",
            "CACHE,       true,  false",
            "STALE_CACHE, true,  true"
    })
    void shouldDocumentCacheExamples(String origin, boolean cached, boolean stale) throws Exception {
        String value = RESPONSES + "['200']" + JSON + ".examples." + origin + ".value";
        document()
                .andExpect(jsonPath(value).isMap())
                .andExpect(jsonPath(value + ".city").value("Berlin"))
                .andExpect(jsonPath(value + ".provider").isNotEmpty())
                .andExpect(jsonPath(value + ".cache.origin").value(origin))
                .andExpect(jsonPath(value + ".cache.cached").value(cached))
                .andExpect(jsonPath(value + ".cache.stale").value(stale));
    }

    @ParameterizedTest(name = "HTTP {0} → {1}")
    @CsvSource({
            "400, MISSING_REQUEST_PARAMETER",
            "400, VALIDATION_FAILED",
            "400, INVALID_CITY",
            "404, CITY_NOT_FOUND",
            "500, INTERNAL_SERVER_ERROR",
            "503, PROVIDER_UNAVAILABLE"
    })
    void shouldDocumentErrorExamples(int statusCode, String code) throws Exception {
        String value = RESPONSES + "['" + statusCode + "']" + PROBLEM + ".examples." + code + ".value";

        var result = document()
                .andExpect(jsonPath(value).isMap())
                .andExpect(jsonPath(value + ".status").value(statusCode))
                .andExpect(jsonPath(value + ".errorCode").value(code))
                .andExpect(jsonPath(value + ".instance").value("/api/v1/weather"))
                .andExpect(jsonPath(value + ".title").isNotEmpty())
                .andExpect(jsonPath(value + ".detail").isNotEmpty())
                .andExpect(jsonPath(value + ".cache").doesNotHaveJsonPath());

        if ("VALIDATION_FAILED".equals(code)) {
            result.andExpect(jsonPath(value + ".errors[0].parameter").value("city"))
                    .andExpect(jsonPath(value + ".errors[0].message").isNotEmpty());
        }
    }

    @Test
    @DisplayName("Swagger UI доступен по настроенному адресу")
    void shouldRedirectToSwaggerUi() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
    }

    @Test
    @DisplayName("Swagger UI использует настройки из application.yaml")
    void shouldExposeSwaggerUiConfiguration() throws Exception {
        mvc.perform(get(DOCS + "/swagger-config").accept(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(DOCS))
                .andExpect(jsonPath("$.displayRequestDuration").value(true))
                .andExpect(jsonPath("$.displayOperationId").value(true))
                .andExpect(jsonPath("$.docExpansion").value("full"))
                .andExpect(jsonPath("$.defaultModelsExpandDepth").value(1))
                .andExpect(jsonPath("$.defaultModelExpandDepth").value(2))
                .andExpect(jsonPath("$.defaultModelRendering").value("example"))
                .andExpect(jsonPath("$.deepLinking").value(true))
                .andExpect(jsonPath("$.showCommonExtensions").value(true))
                .andExpect(jsonPath("$.supportedSubmitMethods", contains("get")));
    }
}