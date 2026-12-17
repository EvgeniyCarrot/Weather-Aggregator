package weather_aggregator.integration.resilience;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.stereotype.Component;
import weather_aggregator.exception.ProviderFailureType;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.util.Objects;

@Component
public class WeatherCircuitBreakerExecutor {

    private final WeatherCircuitBreakers breakers;

    public WeatherCircuitBreakerExecutor(
            WeatherCircuitBreakers breakers
    ) {
        this.breakers = breakers;
    }

    public WeatherData execute(
            WeatherProvider provider,
            Location location
    ) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        var source = Objects.requireNonNull(
                provider.getWeatherSource(),
                "Weather source must not be null"
        );

        var breaker = breakers.forProvider(source);

        try {

            return breaker.executeSupplier(() ->
                    Objects.requireNonNull(
                            provider.getWeatherData(location),
                            "Weather provider must not return null"
                    )
            );

        } catch (CallNotPermittedException denied) {

            throw new WeatherProviderException(
                    source,
                    ProviderFailureType.CIRCUIT_OPEN,
                    "Circuit breaker rejected call to " + source
            );
        }
    }
}