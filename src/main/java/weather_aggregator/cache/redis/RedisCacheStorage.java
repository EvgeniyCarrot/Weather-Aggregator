package weather_aggregator.cache.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.model.CacheStatus;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.exception.InvalidCacheEntryException;

import java.time.Clock;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedisCacheStorage {

    private final StringRedisTemplate redisTemplate;
    private final CacheJsonSerializer serializer;
    private final Clock clock;

    public <T> Optional<CacheEntry<T>> find(
            String key,
            TypeReference<CacheEntry<T>> type,
            CachePolicy policy
    ) {

        try {
            String json = redisTemplate.opsForValue()
                    .get(key);

            if (json == null) {
                return Optional.empty();
            }

            CacheEntry<T> entry =
                    serializer.deserialize(json, type);

            CacheStatus status = policy.resolveStatus(
                    entry,
                    clock.instant()
            );

            if (status == CacheStatus.EXPIRED) {
                return Optional.empty();
            }

            return Optional.of(entry);

        } catch (JacksonException | InvalidCacheEntryException e) {

            log.warn(
                    "Invalid cache entry. Key: {}, reason: {}",
                    key,
                    e.getMessage()
            );

            return Optional.empty();

        } catch (DataAccessException e) {

            log.warn(
                    "Redis read failed. Key: {}, reason: {}",
                    key,
                    e.getMessage()
            );

            return Optional.empty();
        }
    }

    public <T> void save(
            String key,
            T data,
            CachePolicy policy
    ) {

        try {
            CacheEntry<T> entry = new CacheEntry<>(
                    data,
                    clock.instant()
            );

            String json = serializer.serialize(entry);

            redisTemplate.opsForValue()
                    .set(
                            key,
                            json,
                            policy.hardTtl()
                    );

        } catch (JacksonException e) {

            log.warn(
                    "Cache serialization failed. Key: {}, reason: {}",
                    key,
                    e.getMessage()
            );

        } catch (DataAccessException e) {

            log.warn(
                    "Redis write failed. Key: {}, reason: {}",
                    key,
                    e.getMessage()
            );
        }
    }

    public void evict(String key) {

        try {
            redisTemplate.delete(key);

        } catch (DataAccessException e) {

            log.warn(
                    "Redis eviction failed. Key: {}, reason: {}",
                    key,
                    e.getMessage()
            );
        }
    }
}
