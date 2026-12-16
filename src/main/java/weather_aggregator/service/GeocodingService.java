package weather_aggregator.service;

import org.springframework.stereotype.Service;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.validation.CityNameRules;

@Service
public class GeocodingService {

    private final GeocodingProvider geocodingProvider;

    public GeocodingService(GeocodingProvider geocodingProvider) {
        this.geocodingProvider = geocodingProvider;
    }

    public Location resolveLocation(String city) {

        if (!CityNameRules.isValid(city)) {
            throw new InvalidCityException();
        }

        String normalizedCity = CityNameRules.normalizeCityName(city);

        var locations = geocodingProvider.search(normalizedCity);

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
}
