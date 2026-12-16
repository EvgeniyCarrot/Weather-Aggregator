package weather_aggregator.cache.redis;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;

import weather_aggregator.cache.WeatherCache;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RedisWeatherCache implements WeatherCache {

    private static final TypeReference<CacheEntry<WeatherData>>
            WEATHER_TYPE = new TypeReference<>() {};

    private final RedisCacheStorage storage;
    private final CacheKeyFactory keyFactory;
    private final CacheProperties properties;

    @Override
    public Optional<CacheEntry<WeatherData>> find(
            Location location
    ) {

        String key = keyFactory.weather(location);

        return storage.find(
                key,
                WEATHER_TYPE,
                properties.weather()
        );
    }

    @Override
    public void save(
            Location location,
            WeatherData weatherData
    ) {

        String key = keyFactory.weather(location);

        storage.save(
                key,
                weatherData,
                properties.weather()
        );
    }

    @Override
    public void evict(Location location) {

        String key = keyFactory.weather(location);

        storage.evict(key);
    }
}
