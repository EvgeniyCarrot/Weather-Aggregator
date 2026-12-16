package weather_aggregator.cache;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.model.Location;

import java.util.List;
import java.util.Optional;

public interface GeocodingCache {

    Optional<CacheEntry<List<Location>>> find(String city);

    void save(String city, List<Location> locations);

    void evict(String city);
}
