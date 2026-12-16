package weather_aggregator.exception;

public class CityNotFoundException extends RuntimeException {
    public CityNotFoundException(String city) {
        super("City '%s' was not found".formatted(city));
    }
}
