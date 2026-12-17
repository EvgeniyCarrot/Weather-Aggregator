package weather_aggregator.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import weather_aggregator.controller.api.schema.ApiProblemSchema;
import weather_aggregator.controller.dto.WeatherResponse;
import weather_aggregator.validation.ValidCity;

@Tag(
        name = "Weather",
        description = "Operations for retrieving current weather data"
)
@RequestMapping(
        value = "/api/v1/weather",
        produces = MediaType.APPLICATION_JSON_VALUE
)
public interface WeatherApi {

    @Operation(
            operationId = "getWeather",
            summary = "Get current weather by city name",
            description = """
                    Retrieves current weather data for the specified city.

                    The application resolves geographic coordinates
                    and checks Redis for previously cached weather data.

                    If fresh cached data is unavailable, the application
                    requests data from the primary weather provider.

                    If the primary provider fails, the application
                    attempts to use the configured fallback provider.

                    If all available weather providers fail, previously
                    cached stale data may be returned when available
                    within the configured retention period.
                    """
    )
    @ApiResponses({

            @ApiResponse(
                    responseCode = "200",
                    description = "Weather data successfully retrieved",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(
                                    implementation = WeatherResponse.class
                            ),
                            examples = {
                                    @ExampleObject(
                                            name = "PROVIDER",
                                            summary = "Fresh weather from Open-Meteo",
                                            value = WeatherExamples.PROVIDER
                                    ),
                                    @ExampleObject(
                                            name = "CACHE",
                                            summary = "Fresh weather from Redis",
                                            value = WeatherExamples.CACHE
                                    ),
                                    @ExampleObject(
                                            name = "STALE_CACHE",
                                            summary = "Stale weather during a provider outage",
                                            value = WeatherExamples.STALE_CACHE
                                    )
                            }
                    )
            ),

            @ApiResponse(
                    responseCode = "400",
                    description = "Missing or invalid city parameter",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(
                                    implementation = ApiProblemSchema.class
                            ),
                            examples = {
                                    @ExampleObject(
                                            name = "MISSING_REQUEST_PARAMETER",
                                            summary = "Missing city parameter",
                                            value = WeatherExamples.MISSING_REQUEST_PARAMETER
                                    ),
                                    @ExampleObject(
                                            name = "VALIDATION_FAILED",
                                            summary = "Invalid request parameter",
                                            value = WeatherExamples.VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "INVALID_CITY",
                                            summary = "City rejected by the service",
                                            value = WeatherExamples.INVALID_CITY
                                    )
                            }
                    )
            ),

            @ApiResponse(
                    responseCode = "404",
                    description = "The requested city was not found",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(
                                    implementation = ApiProblemSchema.class
                            ),
                            examples = {
                                    @ExampleObject(
                                            name = "CITY_NOT_FOUND",
                                            summary = "Unknown city",
                                            value = WeatherExamples.CITY_NOT_FOUND
                                    )
                            }
                    )
            ),

            @ApiResponse(
                    responseCode = "406",
                    description = "The requested response media type is not supported",
                    content = @Content
            ),

            @ApiResponse(
                    responseCode = "500",
                    description = "An unexpected internal application error occurred",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(
                                    implementation = ApiProblemSchema.class
                            ),
                            examples = {
                                    @ExampleObject(
                                            name = "INTERNAL_SERVER_ERROR",
                                            summary = "Unexpected server error",
                                            value = WeatherExamples.INTERNAL_SERVER_ERROR
                                    )
                            }
                    )
            ),

            @ApiResponse(
                    responseCode = "503",
                    description = """
                Location or weather data is unavailable
                and no usable cached data exists
                """,
                    content = @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(
                                    implementation = ApiProblemSchema.class
                            ),
                            examples = {
                                    @ExampleObject(
                                            name = "PROVIDER_UNAVAILABLE",
                                            summary = "No usable weather data",
                                            value = WeatherExamples.PROVIDER_UNAVAILABLE
                                    )
                            }
                    )
            )
    })
    @GetMapping
    WeatherResponse getWeather(

            @Parameter(
                    name = "city",
                    description = "City name used for geographic location resolution",
                    required = true,
                    example = "Berlin",
                    schema = @Schema(
                            type = "string",
                            minLength = 2,
                            maxLength = 100
                    )
            )
            @RequestParam("city")
            @ValidCity
            String city
    );
}