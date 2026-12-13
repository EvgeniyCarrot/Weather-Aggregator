package weather_aggregator.integration.geocoding;

import weather_aggregator.model.Location;

import java.util.List;

public interface GeocodingProvider {

    List<Location> search(String city);
}
