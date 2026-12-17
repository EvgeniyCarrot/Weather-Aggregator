package weather_aggregator.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.event.CircuitBreakerOnStateTransitionEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import weather_aggregator.integration.resilience.WeatherCircuitBreakerPolicy;

@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CircuitBreakerProperties.class)
public class WeatherCircuitBreakerConfiguration {

    @Bean
    public CircuitBreakerConfig weatherCircuitBreakerConfig(
            CircuitBreakerProperties properties
    ) {

        return CircuitBreakerConfig.custom()

                .slidingWindowType(
                        CircuitBreakerConfig.SlidingWindowType.COUNT_BASED
                )

                .slidingWindowSize(
                        properties.slidingWindowSize()
                )

                .minimumNumberOfCalls(
                        properties.minimumNumberOfCalls()
                )

                .failureRateThreshold(
                        properties.failureRateThreshold()
                )

                .waitDurationInOpenState(
                        properties.waitDurationInOpenState()
                )

                .permittedNumberOfCallsInHalfOpenState(
                        properties.permittedNumberOfCallsInHalfOpenState()
                )

                .automaticTransitionFromOpenToHalfOpenEnabled(
                        false
                )

                .ignoreException(
                        WeatherCircuitBreakerPolicy::shouldIgnore
                )

                .build();
    }

    @Bean
    public CircuitBreakerRegistry weatherCircuitBreakerRegistry(
            CircuitBreakerConfig config
    ) {

        var registry = CircuitBreakerRegistry.of(config);

        registry.getEventPublisher()
                .onEntryAdded(entry ->

                        entry.getAddedEntry()
                                .getEventPublisher()
                                .onStateTransition(
                                        WeatherCircuitBreakerConfiguration::logTransition
                                )
                );

        return registry;
    }

    private static void logTransition(
            CircuitBreakerOnStateTransitionEvent event
    ) {

        var transition = event.getStateTransition();

        var from = transition.getFromState();
        var to = transition.getToState();

        String pattern =
                "Weather circuit breaker: provider={}, from={}, to={}";

        if (to == CircuitBreaker.State.OPEN) {

            log.warn(
                    pattern,
                    event.getCircuitBreakerName(),
                    from,
                    to
            );

        } else {

            log.info(
                    pattern,
                    event.getCircuitBreakerName(),
                    from,
                    to
            );
        }
    }
}