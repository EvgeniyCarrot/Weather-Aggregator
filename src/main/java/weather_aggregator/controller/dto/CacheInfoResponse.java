package weather_aggregator.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.model.DataOrigin;

@Schema(
        name = "CacheInfoResponse",
        description = """
                Information about the origin and freshness
                of the returned weather data.

                Supported combinations:

                - PROVIDER: cached=false, stale=false
                - CACHE: cached=true, stale=false
                - STALE_CACHE: cached=true, stale=true
                """
)
public record CacheInfoResponse(

        @Schema(
                description = """
                        Origin of the returned weather data.

                        - PROVIDER — data retrieved directly
                          from a weather provider.
                        - CACHE — fresh data retrieved from Redis.
                        - STALE_CACHE — stale cached data returned
                          when weather providers are unavailable.
                        """,
                example = "CACHE",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        DataOrigin origin,

        @Schema(
                description = """
                        Indicates whether the weather data was
                        retrieved from Redis.

                        True for CACHE and STALE_CACHE.
                        """,
                example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        boolean cached,

        @Schema(
                description = """
                        Indicates whether the cached weather data
                        has exceeded its soft TTL but remains
                        available within its hard TTL.

                        True only for STALE_CACHE.
                        """,
                example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        boolean stale

) {
    public static CacheInfoResponse from(
            CacheResult<?> result
    ) {
        return new CacheInfoResponse(
                result.origin(),
                result.cached(),
                result.stale()
        );
    }
}