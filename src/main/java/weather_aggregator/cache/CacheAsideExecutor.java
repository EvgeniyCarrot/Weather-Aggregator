package weather_aggregator.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.cache.model.CacheStatus;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.model.DataOrigin;

import java.time.Clock;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class CacheAsideExecutor {

    private final Clock clock;

    public <T> CacheResult<T> execute(
            CachePolicy policy,
            Supplier<Optional<CacheEntry<T>>> cacheReader,
            Supplier<T> provider,
            Consumer<T> cacheWriter
    ) {

        Optional<CacheEntry<T>> cached = cacheReader.get();

        if (cached.isPresent()) {

            CacheEntry<T> entry = cached.get();

            CacheStatus status = policy.resolveStatus(
                    entry,
                    clock.instant()
            );

            if (status == CacheStatus.FRESH) {

                log.debug("Fresh cache hit");

                return new CacheResult<>(
                        entry.data(),
                        DataOrigin.CACHE
                );
            }
        }

        T freshData;

        try {

            freshData = provider.get();

        } catch (ProviderUnavailableException e) {

            Optional<CacheEntry<T>> staleEntry =
                    cached.filter(entry ->
                            policy.resolveStatus(
                                    entry,
                                    clock.instant()
                            ) == CacheStatus.STALE
                    );

            if (staleEntry.isPresent()) {

                log.warn(
                        "Provider unavailable. Returning stale data"
                );

                return new CacheResult<>(
                        staleEntry.get().data(),
                        DataOrigin.STALE_CACHE
                );
            }

            throw e;
        }

        cacheWriter.accept(freshData);

        return new CacheResult<>(
                freshData,
                DataOrigin.PROVIDER
        );
    }
}