package weather_aggregator.cache.model;

import weather_aggregator.model.DataOrigin;

import java.util.Objects;

public record CacheResult<T>(
        T data,
        DataOrigin origin
) {

    public CacheResult {

        Objects.requireNonNull(
                data,
                "Result data must not be null"
        );

        Objects.requireNonNull(
                origin,
                "Data origin must not be null"
        );
    }

    public boolean cached() {
        return origin != DataOrigin.PROVIDER;
    }

    public boolean stale() {
        return origin == DataOrigin.STALE_CACHE;
    }
}
