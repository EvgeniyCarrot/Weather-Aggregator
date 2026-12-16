package weather_aggregator.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import weather_aggregator.exception.CityNotFoundException;
import weather_aggregator.exception.InvalidCityException;
import weather_aggregator.exception.ProviderUnavailableException;
import weather_aggregator.integration.WeatherProvider;
import weather_aggregator.model.Location;
import weather_aggregator.model.WeatherData;
import weather_aggregator.model.WeatherSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class WeatherServiceTest {

    @Mock
    private GeocodingService geocodingService;

    @Mock
    private WeatherProvider weatherProvider;

    @InjectMocks
    private WeatherService weatherService;

    private static final Location BERLIN =
            new Location(
                    "Berlin",
                    "Germany",
                    52.52437,
                    13.41053
            );

    private static final WeatherData BERLIN_WEATHER =
            new WeatherData(
                    BERLIN,
                    5.2,
                    2.1,
                    78,
                    3.5,
                    WeatherSource.OPEN_METEO,
                    Instant.parse("2026-12-15T08:00:00Z")
            );

    @Test
    @DisplayName("Тест проверяет успешное получение данных")
    void shouldRetrieveWeatherForCity() {
        when(geocodingService.resolveLocation("Berlin"))
                .thenReturn(BERLIN);

        when(weatherProvider.getWeatherData(BERLIN))
                .thenReturn(BERLIN_WEATHER);

        var result = weatherService.getWeatherData("Berlin");

        assertThat(result).isEqualTo(BERLIN_WEATHER);
        verify(geocodingService).resolveLocation("Berlin");
        verify(weatherProvider).getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Тест проверяет последовательность вызова сервисом классов-исполнителей")
    void shouldResolveLocationBeforeRequestingWeather() {
        when(geocodingService.resolveLocation("Berlin")).thenReturn(BERLIN);
        when(weatherProvider.getWeatherData(BERLIN)).thenReturn(BERLIN_WEATHER);

        weatherService.getWeatherData("Berlin");

        var result = inOrder(geocodingService, weatherProvider);

        result.verify(geocodingService)
                .resolveLocation("Berlin");

        result.verify(weatherProvider)
                .getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Тест проверяет факт отсутствия города")
    void shouldNotRequestWeatherWhenCityNotFound() {
        var exception = new CityNotFoundException("Saint-Petersburg");

        when(geocodingService.resolveLocation("Saint-Petersburg"))
                .thenThrow(exception);

        assertThatThrownBy(() ->
                weatherService.getWeatherData("Saint-Petersburg"))
                .isSameAs(exception);

        verify(geocodingService).resolveLocation("Saint-Petersburg");
        verifyNoInteractions(weatherProvider);
    }

    @Test
    @DisplayName("Тест проверяет, что сервис поставки географических данных недоступен")
    void shouldNotRequestWeatherWhenGeocodingFailed() {

        var exception = new ProviderUnavailableException("Open-Meteo Geocoding request failed");

        when(geocodingService.resolveLocation("Paris")).thenThrow(exception);

        assertThatThrownBy(() ->
                weatherService.getWeatherData("Paris"))
                .isSameAs(exception);
        verifyNoInteractions(weatherProvider);
    }

    @Test
    @DisplayName("Тест проверяет, что сервис поставки погодных данных недоступен")
    void shouldPropagateWeatherProviderException() {
        var exception = new ProviderUnavailableException(
                "Open-Meteo weather request failed"
        );

        when(geocodingService.resolveLocation("Berlin"))
                .thenReturn(BERLIN);

        when(weatherProvider.getWeatherData(BERLIN))
                .thenThrow(exception);

        assertThatThrownBy(() ->
                weatherService.getWeatherData("Berlin")
        ).isSameAs(exception);

        verify(geocodingService)
                .resolveLocation("Berlin");

        verify(weatherProvider)
                .getWeatherData(BERLIN);
    }

    @Test
    @DisplayName("Тест проверяет, что несуществующий город будет отклонен")
    void shouldNotRequestWeatherForInvalidCity() {

        var exception = new InvalidCityException();

        when(geocodingService.resolveLocation(" "))
                .thenThrow(exception);

        assertThatThrownBy(() ->
                weatherService.getWeatherData(" ")
        ).isSameAs(exception);

        verifyNoInteractions(weatherProvider);
    }
}
