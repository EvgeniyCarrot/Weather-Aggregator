package weather_aggregator.exception;

import lombok.Getter;
import weather_aggregator.model.WeatherSource;

import java.util.Objects;

@Getter
public class WeatherProviderException
        extends ProviderUnavailableException {

  private final WeatherSource source;
  private final ProviderFailureType failureType;
  private final Integer httpStatus;

  public WeatherProviderException(
          WeatherSource source,
          ProviderFailureType failureType,
          String message
  ) {
    this(
            source,
            failureType,
            null,
            message
    );
  }

  public WeatherProviderException(
          WeatherSource source,
          ProviderFailureType failureType,
          Integer httpStatus,
          String message
  ) {
    this(
            source,
            failureType,
            httpStatus,
            message,
            null
    );
  }

  public WeatherProviderException(
          WeatherSource source,
          ProviderFailureType failureType,
          Integer httpStatus,
          String message,
          Throwable cause
  ) {

    super(message, cause);

    this.source = Objects.requireNonNull(
            source,
            "Weather source must not be null"
    );

    this.failureType = Objects.requireNonNull(
            failureType,
            "Failure type must not be null"
    );

    this.httpStatus = httpStatus;
  }

  public boolean isRetryable() {
    return failureType.isRetryable();
  }
}