package weather_aggregator.cache.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.model.CacheStatus;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CachePolicyTest {

    private final CachePolicy policy = new CachePolicy(
            Duration.ofMinutes(10),
            Duration.ofHours(24)
    );

    private final Instant cachedAt =
            Instant.parse("2026-12-16T12:00:00Z");

    private final CacheEntry<String> entry =
            new CacheEntry<>("Berlin", cachedAt);

    @Test
    @DisplayName("Данные актуальны сразу после сохранения")
    void shouldReturnFreshImmediatelyAfterSaving() {

        CacheStatus status =
                policy.resolveStatus(entry, cachedAt);

        assertThat(status).isEqualTo(CacheStatus.FRESH);
    }

    @Test
    @DisplayName("Данные актуальны до истечения Soft TTL")
    void shouldReturnFreshBeforeSoftTtl() {

        Instant now = cachedAt
                .plus(Duration.ofMinutes(10))
                .minusNanos(1);

        CacheStatus status =
                policy.resolveStatus(entry, now);

        assertThat(status).isEqualTo(CacheStatus.FRESH);
    }

    @Test
    @DisplayName("Данные устаревают на границе Soft TTL")
    void shouldReturnStaleAtSoftTtl() {

        Instant now = cachedAt.plus(Duration.ofMinutes(10));

        CacheStatus status =
                policy.resolveStatus(entry, now);

        assertThat(status).isEqualTo(CacheStatus.STALE);
    }

    @Test
    @DisplayName("Устаревшие данные доступны до Hard TTL")
    void shouldReturnStaleBeforeHardTtl() {

        Instant now = cachedAt
                .plus(Duration.ofHours(24))
                .minusNanos(1);

        CacheStatus status =
                policy.resolveStatus(entry, now);

        assertThat(status).isEqualTo(CacheStatus.STALE);
    }

    @Test
    @DisplayName("Срок действия истекает на границе Hard TTL")
    void shouldReturnExpiredAtHardTtl() {

        Instant now = cachedAt.plus(Duration.ofHours(24));

        CacheStatus status =
                policy.resolveStatus(entry, now);

        assertThat(status).isEqualTo(CacheStatus.EXPIRED);
    }

    @Test
    @DisplayName("Запись с датой из будущего непригодна")
    void shouldRejectFutureCacheEntry() {

        Instant now = cachedAt.minusSeconds(1);

        CacheStatus status =
                policy.resolveStatus(entry, now);

        assertThat(status).isEqualTo(CacheStatus.EXPIRED);
    }

    @Test
    @DisplayName("Soft TTL должен быть положительным")
    void shouldRejectZeroSoftTtl() {

        assertThatThrownBy(() ->
                new CachePolicy(
                        Duration.ZERO,
                        Duration.ofHours(24)
                )
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Hard TTL должен превышать Soft TTL")
    void shouldRejectHardTtlLessThanSoftTtl() {

        assertThatThrownBy(() ->
                new CachePolicy(
                        Duration.ofHours(24),
                        Duration.ofMinutes(10)
                )
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Soft TTL и Hard TTL не должны совпадать")
    void shouldRejectEqualTtl() {

        assertThatThrownBy(() ->
                new CachePolicy(
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(10)
                )
        ).isInstanceOf(IllegalArgumentException.class);
    }
}
