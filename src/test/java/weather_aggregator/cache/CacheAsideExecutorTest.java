package weather_aggregator.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.model.DataOrigin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CacheAsideExecutorTest {

    private static final Instant NOW =
            Instant.parse("2026-12-16T12:00:00Z");

    private final CachePolicy policy =
            new CachePolicy(
                    Duration.ofMinutes(10),
                    Duration.ofHours(24)
            );

    @Mock
    private Supplier<Optional<CacheEntry<String>>> cacheReader;

    @Mock
    private Supplier<String> provider;

    @Mock
    private Consumer<String> cacheWriter;

    private CacheAsideExecutor executor;

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                NOW,
                ZoneOffset.UTC
        );

        executor = new CacheAsideExecutor(clock);
    }

    @Test
    @DisplayName("Актуальные данные возвращаются из кэша")
    void shouldReturnFreshCachedData() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Cached weather",
                NOW.minusSeconds(60)
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        var result = executor.execute(
                policy,
                cacheReader,
                provider,
                cacheWriter
        );

        assertThat(result.data())
                .isEqualTo("Cached weather");

        assertThat(result.origin())
                .isEqualTo(DataOrigin.CACHE);

        assertThat(result.cached()).isTrue();
        assertThat(result.stale()).isFalse();

        verify(cacheReader).get();

        verifyNoInteractions(provider, cacheWriter);
    }

    @Test
    @DisplayName("При отсутствии кэша вызывается провайдер")
    void shouldRetrieveDataWhenCacheMiss() {

        when(cacheReader.get())
                .thenReturn(Optional.empty());

        when(provider.get())
                .thenReturn("Fresh weather");

        var result = executor.execute(
                policy,
                cacheReader,
                provider,
                cacheWriter
        );

        assertThat(result.data())
                .isEqualTo("Fresh weather");

        assertThat(result.origin())
                .isEqualTo(DataOrigin.PROVIDER);

        assertThat(result.cached()).isFalse();
        assertThat(result.stale()).isFalse();

        verify(provider).get();

        verify(cacheWriter)
                .accept("Fresh weather");
    }

    @Test
    @DisplayName("Устаревшие данные обновляются через провайдера")
    void shouldRefreshStaleData() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Old weather",
                NOW.minus(Duration.ofHours(2))
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        when(provider.get())
                .thenReturn("Fresh weather");

        var result = executor.execute(
                policy,
                cacheReader,
                provider,
                cacheWriter
        );

        assertThat(result.data())
                .isEqualTo("Fresh weather");

        assertThat(result.origin())
                .isEqualTo(DataOrigin.PROVIDER);

        verify(provider).get();

        verify(cacheWriter)
                .accept("Fresh weather");
    }

    @Test
    @DisplayName("При отказе провайдера возвращаются устаревшие данные")
    void shouldReturnStaleDataWhenProviderFails() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Old weather",
                NOW.minus(Duration.ofHours(2))
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        when(provider.get())
                .thenThrow(new ProviderUnavailableException(
                        "Provider unavailable"
                ));

        var result = executor.execute(
                policy,
                cacheReader,
                provider,
                cacheWriter
        );

        assertThat(result.data())
                .isEqualTo("Old weather");

        assertThat(result.origin())
                .isEqualTo(DataOrigin.STALE_CACHE);

        assertThat(result.cached()).isTrue();
        assertThat(result.stale()).isTrue();

        verifyNoInteractions(cacheWriter);
    }

    @Test
    @DisplayName("При отсутствии резервных данных ошибка передается выше")
    void shouldThrowWhenCacheMissAndProviderFails() {

        when(cacheReader.get())
                .thenReturn(Optional.empty());

        ProviderUnavailableException exception =
                new ProviderUnavailableException(
                        "Provider unavailable"
                );

        when(provider.get()).thenThrow(exception);

        assertThatThrownBy(() ->
                executor.execute(
                        policy,
                        cacheReader,
                        provider,
                        cacheWriter
                )
        ).isSameAs(exception);

        verifyNoInteractions(cacheWriter);
    }

    @Test
    @DisplayName("Запрещено возвращать данные после Hard TTL")
    void shouldRejectExpiredFallback() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Expired weather",
                NOW.minus(Duration.ofHours(25))
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        when(provider.get())
                .thenThrow(new ProviderUnavailableException(
                        "Provider unavailable"
                ));

        assertThatThrownBy(() ->
                executor.execute(
                        policy,
                        cacheReader,
                        provider,
                        cacheWriter
                )
        ).isInstanceOf(ProviderUnavailableException.class);

        verifyNoInteractions(cacheWriter);
    }

    @Test
    @DisplayName("Hard TTL истекает во время запроса к провайдеру")
    void shouldRejectEntryExpiredDuringProviderRequest() {

        Clock clock = mock(Clock.class);

        when(clock.instant()).thenReturn(
                NOW,
                NOW.plusSeconds(3)
        );

        executor = new CacheAsideExecutor(clock);

        CacheEntry<String> entry = new CacheEntry<>(
                "Old weather",
                NOW.minus(Duration.ofHours(24))
                        .plusSeconds(1)
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        when(provider.get())
                .thenThrow(new ProviderUnavailableException(
                        "Provider timeout"
                ));

        assertThatThrownBy(() ->
                executor.execute(
                        policy,
                        cacheReader,
                        provider,
                        cacheWriter
                )
        ).isInstanceOf(ProviderUnavailableException.class);

        verifyNoInteractions(cacheWriter);
    }

    @Test
    @DisplayName("Непредвиденные исключения не скрываются")
    void shouldPropagateUnexpectedException() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Old weather",
                NOW.minus(Duration.ofHours(1))
        );

        when(cacheReader.get())
                .thenReturn(Optional.of(entry));

        when(provider.get())
                .thenThrow(new IllegalStateException(
                        "Unexpected error"
                ));

        assertThatThrownBy(() ->
                executor.execute(
                        policy,
                        cacheReader,
                        provider,
                        cacheWriter
                )
        ).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(cacheWriter);
    }
}
