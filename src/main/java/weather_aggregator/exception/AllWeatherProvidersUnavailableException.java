package weather_aggregator.exception;

import lombok.Getter;

import java.util.List;

@Getter
public class AllWeatherProvidersUnavailableException extends ProviderUnavailableException {

    private final List<WeatherProviderException> failures;

    public AllWeatherProvidersUnavailableException(
            List<WeatherProviderException> failures
    ) {

        super("All weather providers are unavailable");

        this.failures = List.copyOf(failures);

        this.failures.forEach(this::addSuppressed);
    }
}