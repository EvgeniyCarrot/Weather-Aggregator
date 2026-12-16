package weather_aggregator.controller.advice;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.ErrorCode;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.validation.CityNameRules;

import static org.assertj.core.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void shouldHandleCityNotFoundException() {

        ProblemDetail problem =
                handler.handleCityNotFoundException(
                        new CityNotFoundException("UnknownCity")
                );

        assertThat(problem.getStatus()).isEqualTo(404);

        assertThat(problem.getDetail())
                .isEqualTo(
                        "City 'UnknownCity' was not found"
                );

        assertThat(problem.getProperties())
                .containsEntry(
                        "errorCode",
                        ErrorCode.CITY_NOT_FOUND.name()
                );
    }

    @Test
    void shouldHandleInvalidCityException() {

        ProblemDetail problem =
                handler.handleInvalidCityException(
                        new InvalidCityException()
                );

        assertThat(problem.getStatus()).isEqualTo(400);

        assertThat(problem.getDetail())
                .isEqualTo(CityNameRules.ERROR_MESSAGE);

        assertThat(problem.getProperties())
                .containsEntry(
                        "errorCode",
                        ErrorCode.INVALID_CITY.name()
                );
    }

    @Test
    void shouldHandleProviderUnavailableException() {

        ProblemDetail problem =
                handler.handleProviderUnavailableException(
                        new ProviderUnavailableException(
                                "Internal provider connection error"
                        )
                );

        assertThat(problem.getStatus()).isEqualTo(503);

        assertThat(problem.getDetail())
                .isEqualTo(
                        "Weather data is temporarily unavailable"
                );

        assertThat(problem.getProperties())
                .containsEntry(
                        "errorCode",
                        ErrorCode.PROVIDER_UNAVAILABLE.name()
                );
    }

    @Test
    void shouldHideUnexpectedExceptionDetails() {

        ProblemDetail problem =
                handler.handleUnexpectedException(
                        new NullPointerException(
                                "Internal implementation details"
                        )
                );

        assertThat(problem.getStatus()).isEqualTo(500);

        assertThat(problem.getDetail())
                .isEqualTo(
                        "An unexpected internal error occurred"
                )
                .doesNotContain(
                        "Internal implementation details"
                );

        assertThat(problem.getProperties())
                .containsEntry(
                        "errorCode",
                        ErrorCode.INTERNAL_SERVER_ERROR.name()
                );
    }
}