package weather_aggregator.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CityNameValidator implements ConstraintValidator<ValidCity, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext constraintValidatorContext) {
        return CityNameRules.isValid(value);
    }
}