package weather_aggregator.controller.api.schema;

import io.swagger.v3.oas.annotations.media.Schema;
import weather_aggregator.exception.ErrorCode;

import java.net.URI;
import java.util.List;

@Schema(
        name = "ApiProblem",
        description = """
                Standardized error response based on RFC 9457
                Problem Details for HTTP APIs.

                Extended with an application-specific error code
                and optional request validation details.
                """
)
public record ApiProblemSchema(

        @Schema(
                description = "URI reference identifying the problem type",
                type = "string",
                format = "uri-reference",
                example = "about:blank",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED
        )
        URI type,

        @Schema(
                description = "Short description of the HTTP error",
                example = "Bad Request",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        String title,

        @Schema(
                description = "HTTP response status code",
                example = "400",
                minimum = "400",
                maximum = "599",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        int status,

        @Schema(
                description = "Detailed description of the error",
                example = "Request parameter validation failed",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        String detail,

        @Schema(
                description = "URI reference identifying the request",
                type = "string",
                format = "uri-reference",
                example = "/api/v1/weather",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        URI instance,

        @Schema(
                description = "Application-specific error identifier",
                example = "VALIDATION_FAILED",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        ErrorCode errorCode,

        @Schema(
                description = """
                        Request parameter validation errors.
                        Present when request parameter validation fails.
                        """,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED
        )
        List<ValidationErrorSchema> errors

) {
}