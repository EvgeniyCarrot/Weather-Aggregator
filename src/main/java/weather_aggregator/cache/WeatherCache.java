package weather_aggregator.cache;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.util.Optional;

public interface WeatherCache {

    Optional<CacheEntry<WeatherData>> find(Location location);

    void save(Location location, WeatherData weatherData);

    void evict(Location location);
}
