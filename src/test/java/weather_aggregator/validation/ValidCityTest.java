package weather_aggregator.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ValidCityTest {
    
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    private record TestRequest(@ValidCity String city) {}

    @Test
    @DisplayName("Тест проверяет корректность выполнения аннотации")
    void shouldAcceptValidCity() {
        var value = validator.validate(new TestRequest("  Berlin  "));

        assertThat(value).isEmpty();
    }

    @Test
    @DisplayName("Тест проверяет отклонение некорректного случая, ожидаемый пут и тест ошибки")
    void shouldRejectInvalidCity() {
        var value = validator.validate(new TestRequest(" A "));

        assertThat(value).hasSize(1)
                .allSatisfy(error -> {
                        assertThat(error.getMessage())
                                .isEqualTo(CityNameRules.ERROR_MESSAGE);
                        assertThat(
                                error.getPropertyPath().toString()
                        ).isEqualTo("city");
                });
    }

    @Test
    @DisplayName("Тест проверяет обработку null знаечний")
    void shouldRejectNullCity() {
        var violations = validator.validate(
                new TestRequest(null)
        );

        assertThat(violations).hasSize(1);
    }
}
