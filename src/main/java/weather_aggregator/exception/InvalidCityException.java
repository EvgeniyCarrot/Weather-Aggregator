package weather_aggregator.exception;

import weather_aggregator.validation.CityNameRules;

public class InvalidCityException
        extends IllegalArgumentException {

    public InvalidCityException() {
        super(CityNameRules.ERROR_MESSAGE);
    }
}
