package weather_aggregator.integration.resolver;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import weather_aggregator.exception.AllWeatherProvidersUnavailableException;
import weather_aggregator.exception.WeatherProviderException;
import weather_aggregator.integration.WeatherGateway;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@Component
public class WeatherProviderResolver implements WeatherGateway {

    private final List<WeatherProvider> providers;

    public WeatherProviderResolver(
            List<WeatherProvider> providers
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
    }

    @Override
    public WeatherData getWeatherData(Location location) {

        Objects.requireNonNull(
                location,
                "Location must not be null"
        );

        List<WeatherProviderException> failures =
                new ArrayList<>();

        for (WeatherProvider provider : providers) {

            try {

                WeatherData weatherData = Objects.requireNonNull(
                        provider.getWeatherData(location),
                        "Weather provider must not return null"
                );

                if (!failures.isEmpty()) {

                    log.info(
                            "Weather fallback succeeded: provider={}, failedAttempts={}",
                            weatherData.weatherSource(),
                            failures.size()
                    );
                }

                return weatherData;

            } catch (WeatherProviderException e) {

                failures.add(e);

                log.warn(
                        "Weather provider failed: provider={}, type={}, status={}, retryable={}",
                        e.getSource(),
                        e.getFailureType(),
                        e.getHttpStatus(),
                        e.isRetryable()
                );
            }
        }

        log.warn(
                "All weather providers failed: attempts={}",
                failures.size()
        );

        throw new AllWeatherProvidersUnavailableException(
                failures
        );
    }
}