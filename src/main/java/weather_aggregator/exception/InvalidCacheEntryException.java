package weather_aggregator.exception;

public class InvalidCacheEntryException extends RuntimeException {
    public InvalidCacheEntryException(String message) {
        super(message);
    }
}
