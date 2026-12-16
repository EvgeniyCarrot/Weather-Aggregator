package weather_aggregator.controller.dto;

import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.model.DataOrigin;

public record CacheInfoResponse(
        DataOrigin origin,
        boolean cached,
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
