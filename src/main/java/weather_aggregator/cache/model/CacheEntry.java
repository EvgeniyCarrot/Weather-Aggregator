package weather_aggregator.cache.model;

import java.time.Instant;
import java.util.Objects;

public record CacheEntry<T>(
        T data,
        Instant cachedAt
) {
    public CacheEntry {
        Objects.requireNonNull(data, "Cache data must not be null");
        Objects.requireNonNull(cachedAt, "CachedAt must not be null");
    }
}


