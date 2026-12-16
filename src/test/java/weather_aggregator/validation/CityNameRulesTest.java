package weather_aggregator.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class CityNameRulesTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Berlin",
            "Bern",
            "New York",
            "Москва",
            "Saint-Étienne"
    })
    @DisplayName("Тест должен принять все имена городов")
    void shouldAcceptValidCityNames(String city) {
        assertThat(CityNameRules.isValid(city))
                .isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "   ",
            "\n",
            "A",
            "\t",
            "a"
    })
    @DisplayName("Тест должен отклонить все некорректные имена городов")
    void shouldNotAcceptInvalidCityNames(String city) {
        assertThat(CityNameRules.isValid(city)).isFalse();
    }

    @Test
    @DisplayName("Тест должен принять корректную длину названия города")
    void shouldAcceptValidMaxCityNameLength() {
        assertThat(CityNameRules.isValid("A".repeat(100)))
                .isTrue();
    }

    @Test
    @DisplayName("Тест должен отклонить некорректную длину названия города")
    void shouldRejectInvalidMaxCityNameLength() {
        assertThat(CityNameRules.isValid("A".repeat(101)))
                .isFalse();
    }

    @Test
    @DisplayName("Тест должен принять корректную версию города после валидации")
    void shouldValidateLengthAfterNormalization() {
        String city = " ".repeat(100) + "Berlin";

        assertThat(CityNameRules.isValid(city))
                .isTrue();
    }

    @Test
    @DisplayName("Тест должен нормализовать имя города и принять его")
    void shouldNormalizeCityName() {
        assertThat(
                CityNameRules.normalizeCityName("  Berlin  ")
        ).isEqualTo("Berlin");
    }
}
