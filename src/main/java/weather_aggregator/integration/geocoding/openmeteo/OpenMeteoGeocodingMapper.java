package weather_aggregator.integration.geocoding.openmeteo;

import org.springframework.stereotype.Component;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.geocoding.openmeteo.dto.OpenMeteoLocationDto;
import weather_aggregator.model.Location;

@Component
public class OpenMeteoGeocodingMapper {

    public Location toLocation(OpenMeteoLocationDto locationDto) {

        if (locationDto == null ||
                locationDto.name() == null ||
                locationDto.name().isBlank() ||
                locationDto.country() == null ||
                locationDto.country().isBlank() ||
                locationDto.latitude() == null ||
                locationDto.longitude() == null ||
                !Double.isFinite(locationDto.latitude()) ||
                !Double.isFinite(locationDto.longitude()) ||
                Math.abs(locationDto.latitude()) > 90 ||
                Math.abs(locationDto.longitude()) > 180) {
            throw new ProviderUnavailableException("Invalid Open-Meteo geocoding response");
        }
        return new Location(
                locationDto.name(),
                locationDto.country(),
                locationDto.latitude(),
                locationDto.longitude()
        );
    }
}
