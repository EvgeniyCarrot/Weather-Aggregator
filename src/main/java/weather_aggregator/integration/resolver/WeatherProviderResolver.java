package weather_aggregator.integration.resolver;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import weather_aggregator.exception.AllWeatherProvidersUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherGateway;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.integration.resilience.WeatherCircuitBreakerExecutor;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@Component
public class WeatherProviderResolver implements WeatherGateway {

    private final List<WeatherProvider> providers;
    private final WeatherCircuitBreakerExecutor executor;

    public WeatherProviderResolver(
            List<WeatherProvider> providers,
            WeatherCircuitBreakerExecutor executor
    ) {

        Objects.requireNonNull(
                providers,
                "Weather providers must not be null"
        );

        if (providers.isEmpty()) {

            throw new IllegalStateException(
                    "At least one weather provider must be configured"
            );
        }

        this.providers = List.copyOf(providers);

        this.executor = Objects.requireNonNull(
                executor,
                "Executor must not be null"
        );
    }

    @Override
    public WeatherData getWeatherData(Location location) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        var failures = new ArrayList<WeatherProviderException>();

        for (var provider : providers) {

            try {

                var data = executor.execute(
                        provider,
                        location
                );

                if (!failures.isEmpty()) {

                    log.info(
                            "Weather fallback succeeded: provider={}, priorFailures={}",
                            data.weatherSource(),
                            failures.size()
                    );
                }

                return data;

            } catch (WeatherProviderException e) {

                failures.add(e);

                log.debug(
                        "Weather provider unavailable: provider={}, type={}, status={}",
                        e.getSource(),
                        e.getFailureType(),
                        e.getHttpStatus()
                );
            }
        }

        log.warn(
                "All weather providers unavailable: providers={}",
                failures.size()
        );

        throw new AllWeatherProvidersUnavailableException(
                failures
        );
    }
}