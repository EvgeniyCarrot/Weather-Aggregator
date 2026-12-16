package weather_aggregator.cache.policy;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.model.CacheStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record CachePolicy(
        Duration softTtl,
        Duration hardTtl
) {
    public CachePolicy {

        Objects.requireNonNull(softTtl, "Soft TTL must not be null");
        Objects.requireNonNull(hardTtl, "Hard TTL must not be null");

        if (softTtl.isNegative() || softTtl.isZero()) {
            throw new IllegalArgumentException(
                    "Soft TTL must be positive"
            );
        }

        if (hardTtl.compareTo(softTtl) <= 0) {
            throw new IllegalArgumentException(
                    "Hard TTL must be greater than Soft TTL"
            );
        }
    }

    public CacheStatus resolveStatus(
            CacheEntry<?> entry,
            Instant now
    ) {

        Objects.requireNonNull(entry, "Cache entry must not be null");
        Objects.requireNonNull(now, "Current time must not be null");

        Duration age = Duration.between(
                entry.cachedAt(),
                now
        );

        if (age.isNegative()) {
            return CacheStatus.EXPIRED;
        }

        if (age.compareTo(hardTtl) >= 0) {
            return CacheStatus.EXPIRED;
        }

        if (age.compareTo(softTtl) >= 0) {
            return CacheStatus.STALE;
        }

        return CacheStatus.FRESH;
    }
}
