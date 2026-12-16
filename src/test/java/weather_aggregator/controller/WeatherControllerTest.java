package weather_aggregator.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.controller.mapper.WeatherResponseMapper;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.ErrorCode;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.model.DataOrigin;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;
import weather_aggregator.service.WeatherService;
import weather_aggregator.validation.CityNameRules;

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(WeatherController.class)
@Import(WeatherResponseMapper.class)
public class WeatherControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WeatherService weatherService;

    private static final String WEATHER_URL =
            "/api/v1/weather";

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final CacheResult<WeatherData> BERLIN_WEATHER =
            new CacheResult<WeatherData>(
                    new WeatherData(
                        BERLIN,
                        5.2,
                        2.1,
                        78,
                        3.5,
                        WeatherSource.OPEN_METEO,
                        Instant.parse("2026-12-15T08:00:00Z")
                    ),
                    DataOrigin.CACHE
            );

    @Test
    @DisplayName("Тест проверяет корректные данные от клиента и должен вернуть 200 ответ")
    void shouldReturnWeatherForValidCity() throws Exception {

        when(weatherService.getWeatherData("Berlin"))
                .thenReturn(BERLIN_WEATHER);

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", "Berlin")
                                .accept(MediaType.APPLICATION_JSON)
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andExpect(jsonPath("$.city").value("Berlin"))
                .andExpect(jsonPath("$.country").value("Germany"))
                .andExpect(jsonPath("$.temperature").value(5.2))
                .andExpect(jsonPath("$.feelsLike").value(2.1))
                .andExpect(jsonPath("$.humidity").value(78))
                .andExpect(jsonPath("$.windSpeed").value(3.5))
                .andExpect(jsonPath("$.provider").value("OPEN_METEO"))
                .andExpect(jsonPath("$.observedAt")
                        .value("2026-12-15T08:00:00Z"))
                .andExpect(jsonPath("$.location").doesNotExist())
                .andExpect(jsonPath("$.latitude").doesNotExist())
                .andExpect(jsonPath("$.longitude").doesNotExist())
                .andExpect(jsonPath("$.weatherSource").doesNotExist());

        verify(weatherService).getWeatherData("Berlin");
    }

    @Test
    @DisplayName("Тест проверяет поступающие данные при наличии пробелов у города")
    void shouldAcceptCityWithSurroundingWhitespace()
            throws Exception {

        String city = "  Berlin  ";

        when(weatherService.getWeatherData(city))
                .thenReturn(BERLIN_WEATHER);

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", city)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Berlin"));

        verify(weatherService).getWeatherData(city);
    }

    @Test
    @DisplayName("Тест проверяет отсутствующий параметр у запроса и бросает 400 ошибку")
    void shouldReturnBadRequestWhenCityParameterIsMissing()
            throws Exception {

        mockMvc.perform(
                        get(WEATHER_URL)
                                .accept(
                                        MediaType.APPLICATION_JSON,
                                        MediaType.APPLICATION_PROBLEM_JSON
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value(
                        "Required request parameter 'city' is missing"
                ))
                .andExpect(jsonPath("$.instance").value(WEATHER_URL))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.MISSING_REQUEST_PARAMETER.name()
                ));

        verifyNoInteractions(weatherService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "   ",
            "A",
            " A ",
            "\t",
            "\n"
    })
    @DisplayName("Тест проверяет корректную работоспособность кастомной аннотации, которая валидирует входящие данные")
    void shouldReturnBadRequestForInvalidCity(String city)
            throws Exception {

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", city)
                                .accept(
                                        MediaType.APPLICATION_JSON,
                                        MediaType.APPLICATION_PROBLEM_JSON
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.VALIDATION_FAILED.name()
                ))
                .andExpect(jsonPath("$.detail").value(
                        "Request parameter validation failed"
                ))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].parameter")
                        .value("city"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value(CityNameRules.ERROR_MESSAGE));

        verifyNoInteractions(weatherService);
    }

    @Test
    @DisplayName("Тест проверяет крайний случай с длинной входных данных более 100")
    void shouldRejectCityExceedingMaximumLength()
            throws Exception {

        String city = "A".repeat(
                CityNameRules.MAX_LENGTH + 1
        );

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", city)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.VALIDATION_FAILED.name()
                ))
                .andExpect(jsonPath("$.errors[0].message")
                        .value(CityNameRules.ERROR_MESSAGE));

        verifyNoInteractions(weatherService);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 100})
    @DisplayName("Тест проверяет допустимые границы входных данных")
    void shouldAcceptCityAtLengthBoundaries(int length)
            throws Exception {

        String city = "A".repeat(length);

        when(weatherService.getWeatherData(city))
                .thenReturn(BERLIN_WEATHER);

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", city)
                )
                .andExpect(status().isOk());

        verify(weatherService).getWeatherData(city);
    }

    @Test
    @DisplayName("Тест фиксирует пойманные некорректные данные и отдает 404 ответ")
    void shouldReturnNotFoundWhenCityDoesNotExist()
            throws Exception {

        String city = "UnknownCity";

        when(weatherService.getWeatherData(city))
                .thenThrow(new CityNotFoundException(city));

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", city)
                )
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value(
                        "City 'UnknownCity' was not found"
                ))
                .andExpect(jsonPath("$.instance").value(WEATHER_URL))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.CITY_NOT_FOUND.name()
                ));

        verify(weatherService).getWeatherData(city);
    }

    @Test
    @DisplayName("Тест фиксирует ошибку внешнего API и отдает 503 ответ на запрос")
    void shouldReturnServiceUnavailableWhenProviderFails()
            throws Exception {

        when(weatherService.getWeatherData("Berlin"))
                .thenThrow(
                        new ProviderUnavailableException(
                                "Internal provider connection error"
                        )
                );

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", "Berlin")
                )
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title")
                        .value("Service Unavailable"))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.PROVIDER_UNAVAILABLE.name()
                ))
                .andExpect(jsonPath("$.detail").value(
                        "Weather data is temporarily unavailable"
                ))
                .andExpect(jsonPath("$.instance").value(WEATHER_URL))
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.cause").doesNotExist());

        verify(weatherService).getWeatherData("Berlin");
    }

    @Test
    @DisplayName("Тест имитирует ошибку, возникающую на уровне сервиса и прошедшую валидацию на уровне контроллера")
    void shouldHandleInvalidCityExceptionFromService()
            throws Exception {

        when(weatherService.getWeatherData("Berlin"))
                .thenThrow(new InvalidCityException());

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", "Berlin")
                )
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.INVALID_CITY.name()
                ))
                .andExpect(jsonPath("$.detail")
                        .value(CityNameRules.ERROR_MESSAGE));

        verify(weatherService).getWeatherData("Berlin");
    }

    @Test
    @DisplayName("Тест проверяет возникновение неожиданной серверной ошибки и отдает 500 ответ, не раскрывая деталей")
    void shouldReturnInternalServerErrorWithoutSensitiveDetails()
            throws Exception {

        when(weatherService.getWeatherData("Berlin"))
                .thenThrow(
                        new IllegalStateException(
                                "Internal implementation details"
                        )
                );

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", "Berlin")
                )
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.INTERNAL_SERVER_ERROR.name()
                ))
                .andExpect(jsonPath("$.detail").value(
                        "An unexpected internal error occurred"
                ))
                .andExpect(jsonPath("$.exception").doesNotExist())
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.cause").doesNotExist())
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(
                                containsString(
                                        "Internal implementation details"
                                )
                        )
                ));

        verify(weatherService).getWeatherData("Berlin");
    }

    @Test
    @DisplayName("Тест проверяет доступность недоступность метода POST для маппинга, который ожидает метод GET")
    void shouldReturnMethodNotAllowedForPostRequest()
            throws Exception {

        mockMvc.perform(
                        post(WEATHER_URL)
                                .param("city", "Berlin")
                )
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(header().string(
                        "Allow",
                        containsString("GET")
                ))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.errorCode").value(
                        ErrorCode.REQUEST_ERROR.name()
                ));

        verifyNoInteractions(weatherService);
    }

    @Test
    @DisplayName("Тест проверяет, как программа отклоняет некорректный формат возвращаемых данных")
    void shouldReturnNotAcceptableForUnsupportedMediaType()
            throws Exception {

        mockMvc.perform(
                        get(WEATHER_URL)
                                .param("city", "Berlin")
                                .accept(MediaType.APPLICATION_XML)
                )
                .andExpect(status().isNotAcceptable());

        verifyNoInteractions(weatherService);
    }
}
