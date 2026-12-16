package weather_aggregator.validation;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CityNameRules {

    private static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 100;
    public static final String ERROR_MESSAGE = "City name must contain between 2 and 100 characters";

    public static String normalizeCityName(String city) {
        return city == null ? null : city.strip();
    }

    public static boolean isValid(String city) {

        String normalize = normalizeCityName(city);

        return normalize != null &&
                !normalize.isBlank() &&
                normalize.length() >= MIN_LENGTH &&
                normalize.length() <= MAX_LENGTH;
    }
}