package weather_aggregator.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import weather_aggregator.cache.CacheAsideExecutor;
import weather_aggregator.cache.GeocodingCache;
import weather_aggregator.cache.model.CacheResult;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.validation.CityNameRules;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GeocodingService {

    private final GeocodingProvider geocodingProvider;
    private final GeocodingCache geocodingCache;
    private final CacheAsideExecutor cacheAsideExecutor;
    private final CacheProperties cacheProperties;

    public Location resolveLocation(String city) {

        if (!CityNameRules.isValid(city)) {
            throw new InvalidCityException();
        }

        String normalizedCity =
                CityNameRules.normalizeCityName(city);

        var locations = searchWithOrigin(normalizedCity)
                .data();

        if (locations.isEmpty()) {
            throw new CityNotFoundException(normalizedCity);
        }

        return locations.stream()
                .filter(location ->
                        normalizedCity.equalsIgnoreCase(
                                location.city()
                        )
                )
                .findFirst()
                .orElseGet(locations::getFirst);
    }

    private CacheResult<List<Location>> searchWithOrigin(
            String normalizedCity
    ) {

        return cacheAsideExecutor.execute(

                cacheProperties.geocoding(),

                () -> geocodingCache.find(normalizedCity),

                () -> geocodingProvider.search(normalizedCity),

                locations -> geocodingCache.save(
                        normalizedCity,
                        locations
                )
        );
    }
}
