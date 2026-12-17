package weather_aggregator.integration;

import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

public interface WeatherGateway {
    WeatherData getWeatherData(Location location);
}
