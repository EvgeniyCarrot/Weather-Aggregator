package weather_aggregator.controller.advice;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.ErrorCode;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;

import java.util.List;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(CityNotFoundException.class)
    public ProblemDetail handleCityNotFoundException(CityNotFoundException e) {
        return createProblem(HttpStatus.NOT_FOUND, e.getMessage(), ErrorCode.CITY_NOT_FOUND);
    }

    @ExceptionHandler(InvalidCityException.class)
    public ProblemDetail handleInvalidCityException(InvalidCityException e) {
        return createProblem(HttpStatus.BAD_REQUEST, e.getMessage(), ErrorCode.INVALID_CITY);
    }

    @ExceptionHandler(ProviderUnavailableException.class)
    public ProblemDetail handleProviderUnavailableException(ProviderUnavailableException e) {
        log.warn("Weather data provider unavailable", e);
        return createProblem(HttpStatus.SERVICE_UNAVAILABLE,
                "Weather data is temporarily unavailable",
                ErrorCode.PROVIDER_UNAVAILABLE);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(Exception e) {
        log.error("Unexpected application error", e);
        return createProblem(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred",
                ErrorCode.INTERNAL_SERVER_ERROR);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMissingServletRequestParameter
            (MissingServletRequestParameterException ex,
             HttpHeaders headers,
             HttpStatusCode status,
             WebRequest request) {

        ProblemDetail problemDetail = createProblem(status,
                "Required request parameter '%s' is missing".formatted(ex.getParameterName()),
                ErrorCode.MISSING_REQUEST_PARAMETER);

        return handleExceptionInternal(
                ex,
                problemDetail,
                headers,
                status,
                request
        );
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException
            (HandlerMethodValidationException ex,
             HttpHeaders headers,
             HttpStatusCode status,
             WebRequest request) {

        if (ex.isForReturnValue()) {
            log.error("Controller return exception in value validation", ex);

        ProblemDetail problemDetail = createProblem(
                status,
                "An unexpected internal error occurred",
                ErrorCode.INTERNAL_SERVER_ERROR
        );

        return handleExceptionInternal(
                ex,
                problemDetail,
                headers,
                status,
                request);
        }

        List<Map<String, String>> errors =
                ex.getParameterValidationResults()
                        .stream()
                        .flatMap(result -> {

                            String parameter =
                                    result.getMethodParameter()
                                            .getParameterName();

                            String parameterName =
                                    parameter != null
                                            ? parameter
                                            : "unknown";

                            return result.getResolvableErrors()
                                    .stream()
                                    .map(error -> Map.of(
                                            "parameter",
                                            parameterName,
                                            "message",
                                            error.getDefaultMessage() != null
                                                    ? error.getDefaultMessage()
                                                    : "Invalid value"
                                    ));
                        })
                        .toList();

        ProblemDetail problem = createProblem(
                status,
                "Request parameter validation failed",
                ErrorCode.VALIDATION_FAILED
        );

        problem.setProperty("errors", errors);

        return handleExceptionInternal(
                ex,
                problem,
                headers,
                status,
                request
        );
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {
        if (body instanceof ProblemDetail problem) {

            var properties = problem.getProperties();

            if (properties == null ||
                    !properties.containsKey("errorCode")) {

                ErrorCode errorCode =
                        statusCode.is5xxServerError()
                                ? ErrorCode.INTERNAL_SERVER_ERROR
                                : ErrorCode.REQUEST_ERROR;

                problem.setProperty(
                        "errorCode",
                        errorCode.name()
                );
            }
        }

        return super.createResponseEntity(
                body,
                headers,
                statusCode,
                request
        );
    }

    private ProblemDetail createProblem(HttpStatusCode httpStatus, String message, ErrorCode errorCode) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, message);
        problemDetail.setProperty("errorCode", errorCode.name());
        return problemDetail;
    }
}