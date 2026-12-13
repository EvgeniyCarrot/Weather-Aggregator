package weather_aggregator.integration;

import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

public interface WeatherProvider { //Для всех внешних провайдеров единый контракт данных

    WeatherData getWeatherData(Location location);

    WeatherSource getWeatherSource();
}
