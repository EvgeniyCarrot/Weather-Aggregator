package weather_aggregator.integration.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import weather_aggregator.model.WeatherSource;

@Component
@RequiredArgsConstructor
public class WeatherCircuitBreakers {

    private final CircuitBreakerRegistry registry;

    public CircuitBreaker forProvider(WeatherSource source) {
        String name = switch (source) {
            case OPEN_METEO -> "open-meteo";
            case OPEN_WEATHER -> "open-weather";
        };
        return registry.circuitBreaker(name);
    }
}