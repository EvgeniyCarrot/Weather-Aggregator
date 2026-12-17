package weather_aggregator.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.DateTimeException;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeatherDataFactoryTest {

    private static final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053
    );

    private static final Double TEMPERATURE = 5.2;
    private static final Double FEELS_LIKE = 2.1;
    private static final Integer HUMIDITY = 78;
    private static final Double WIND_SPEED = 3.5;
    private static final Long TIMESTAMP = 1797163200L;

    private static final WeatherSource SOURCE =
            WeatherSource.OPEN_WEATHER;

    @ParameterizedTest
    @EnumSource(WeatherSource.class)
    @DisplayName("Создание WeatherData для каждого поставщика")
    void shouldCreateWeatherData(WeatherSource source) {

        WeatherData result = WeatherDataFactory.create(
                BERLIN,
                TEMPERATURE,
                FEELS_LIKE,
                HUMIDITY,
                WIND_SPEED,
                TIMESTAMP,
                source
        );

        assertThat(result.location()).isSameAs(BERLIN);
        assertThat(result.temperature()).isEqualTo(TEMPERATURE);
        assertThat(result.feelsLike()).isEqualTo(FEELS_LIKE);
        assertThat(result.humidity()).isEqualTo(HUMIDITY);
        assertThat(result.windSpeed()).isEqualTo(WIND_SPEED);
        assertThat(result.weatherSource()).isEqualTo(source);

        assertThat(result.observedAt())
                .isEqualTo(Instant.ofEpochSecond(TIMESTAMP));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
    })
    @DisplayName("Отклонение некорректной температуры")
    void shouldRejectInvalidTemperature(Double temperature) {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        temperature,
                        FEELS_LIKE,
                        HUMIDITY,
                        WIND_SPEED,
                        TIMESTAMP,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid temperature");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
    })
    @DisplayName("Отклонение некорректной ощущаемой температуры")
    void shouldRejectInvalidFeelsLike(Double feelsLike) {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        feelsLike,
                        HUMIDITY,
                        WIND_SPEED,
                        TIMESTAMP,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid feels-like temperature");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {-1, 101})
    @DisplayName("Отклонение некорректной влажности")
    void shouldRejectInvalidHumidity(Integer humidity) {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        FEELS_LIKE,
                        humidity,
                        WIND_SPEED,
                        TIMESTAMP,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid humidity");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100})
    @DisplayName("Поддержка граничных значений влажности")
    void shouldAcceptBoundaryHumidity(int humidity) {

        var result = WeatherDataFactory.create(
                BERLIN,
                TEMPERATURE,
                FEELS_LIKE,
                humidity,
                WIND_SPEED,
                TIMESTAMP,
                SOURCE
        );

        assertThat(result.humidity()).isEqualTo(humidity);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {
            -0.1,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
    })
    @DisplayName("Отклонение некорректной скорости ветра")
    void shouldRejectInvalidWindSpeed(Double windSpeed) {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        FEELS_LIKE,
                        HUMIDITY,
                        windSpeed,
                        TIMESTAMP,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid wind speed");
    }

    @Test
    @DisplayName("Поддержка нулевой скорости ветра")
    void shouldAcceptZeroWindSpeed() {

        var result = WeatherDataFactory.create(
                BERLIN,
                TEMPERATURE,
                FEELS_LIKE,
                HUMIDITY,
                0.0,
                TIMESTAMP,
                SOURCE
        );

        assertThat(result.windSpeed()).isZero();
    }

    @Test
    @DisplayName("Поддержка отрицательной температуры")
    void shouldAcceptNegativeTemperature() {

        var result = WeatherDataFactory.create(
                BERLIN,
                -25.5,
                -31.2,
                HUMIDITY,
                WIND_SPEED,
                TIMESTAMP,
                SOURCE
        );

        assertThat(result.temperature()).isEqualTo(-25.5);
        assertThat(result.feelsLike()).isEqualTo(-31.2);
    }

    @Test
    @DisplayName("Отклонение отсутствующего времени наблюдения")
    void shouldRejectMissingTimestamp() {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        FEELS_LIKE,
                        HUMIDITY,
                        WIND_SPEED,
                        null,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Missing timestamp");
    }

    @ParameterizedTest
    @ValueSource(longs = {
            Long.MIN_VALUE,
            Long.MAX_VALUE
    })
    @DisplayName("Отклонение времени за пределами диапазона Instant")
    void shouldRejectInvalidTimestamp(Long timestamp) {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        FEELS_LIKE,
                        HUMIDITY,
                        WIND_SPEED,
                        timestamp,
                        SOURCE
                )
        )
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageContaining("Invalid timestamp")
                .hasCauseInstanceOf(DateTimeException.class);
    }

    @Test
    @DisplayName("Отклонение отсутствующего местоположения")
    void shouldRejectNullLocation() {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        null,
                        TEMPERATURE,
                        FEELS_LIKE,
                        HUMIDITY,
                        WIND_SPEED,
                        TIMESTAMP,
                        SOURCE
                )
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Location must not be null");
    }

    @Test
    @DisplayName("Отклонение отсутствующего источника данных")
    void shouldRejectNullWeatherSource() {

        assertThatThrownBy(() ->
                WeatherDataFactory.create(
                        BERLIN,
                        TEMPERATURE,
                        FEELS_LIKE,
                        HUMIDITY,
                        WIND_SPEED,
                        TIMESTAMP,
                        null
                )
        )
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Weather source must not be null");
    }
}
