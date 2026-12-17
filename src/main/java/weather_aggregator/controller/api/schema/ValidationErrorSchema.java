package weather_aggregator.controller.api.schema;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
        name = "ValidationError",
        description = "Details of a request parameter validation error"
)
public record ValidationErrorSchema(

        @Schema(
                description = "Name of the invalid request parameter",
                example = "city",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        String parameter,

        @Schema(
                description = "Description of the validation violation",
                example = "City name must contain between 2 and 100 characters",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        String message

) {
}