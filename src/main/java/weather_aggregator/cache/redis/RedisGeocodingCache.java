package weather_aggregator.cache.redis;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import weather_aggregator.cache.GeocodingCache;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.model.Location;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RedisGeocodingCache implements GeocodingCache {

    private static final TypeReference<CacheEntry<List<Location>>>
            GEOCODING_TYPE = new TypeReference<>() {};

    private final RedisCacheStorage storage;
    private final CacheKeyFactory keyFactory;
    private final CacheProperties properties;

    @Override
    public Optional<CacheEntry<List<Location>>> find(
            String city
    ) {

        String key = keyFactory.geocoding(city);

        return storage.find(
                key,
                GEOCODING_TYPE,
                properties.geocoding()
        ).filter(entry -> !entry.data().isEmpty()
                && entry.data().stream().allMatch(
                java.util.Objects::nonNull
        ));
    }

    @Override
    public void save(
            String city,
            List<Location> locations
    ) {

        if (locations.isEmpty()) {
            return;
        }

        String key = keyFactory.geocoding(city);

        storage.save(
                key,
                List.copyOf(locations),
                properties.geocoding()
        );
    }

    @Override
    public void evict(String city) {

        String key = keyFactory.geocoding(city);

        storage.evict(key);
    }
}
