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
import weather_aggregator.integration.geocoding.GeocodingProvider;
import weather_aggregator.model.Location;
import weather_aggregator.validation.CityNameRules;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class GeocodingServiceTest {

    @Mock
    private GeocodingProvider geocodingProvider;

    @InjectMocks
    private GeocodingService geocodingService;

    private final Location BERLIN = new Location(
            "Berlin",
            "Germany",
            52.52437,
            13.41053);

    private final Location BERN = new Location(
            "Bern",
            "Switzerland",
            46.94809,
            7.44744
    );

    @Test
    @DisplayName("Тест для получения города")
    void shouldResolveLocation() {

        when(geocodingProvider.search("Berlin"))
                .thenReturn(List.of(BERLIN));

        var location = geocodingService.resolveLocation("Berlin");

        assertThat(location).isEqualTo(BERLIN);
        verify(geocodingProvider).search("Berlin");
    }

    @Test
    @DisplayName("Тест проверяет нормализацию данных")
    void shouldNormalizeCity() {
        when(geocodingProvider.search("Berlin"))
                .thenReturn(List.of(BERLIN));

        var location = geocodingService.resolveLocation(" Berlin ");

        assertThat(location).isEqualTo(BERLIN);
        verify(geocodingProvider).search("Berlin");
    }

    @Test
    @DisplayName("Тест проверяет приоритетность точного совпадения данных")
    void shouldPreferExtractCityName() {
        when(geocodingProvider.search("berlin")).thenReturn(List.of(BERN, BERLIN));

        var location = geocodingService.resolveLocation("berlin");

        assertThat(location).isEqualTo(BERLIN);
    }

    @Test
    @DisplayName("Тест должен выбрать первый результат из-за отсуствия точного совпадения")
    void shouldReturnFirstResultWhenNoExtractMatches() {
        when(geocodingProvider.search("Ber")).thenReturn(List.of(BERLIN, BERN));

        var location = geocodingService.resolveLocation("Ber");

        assertThat(location).isEqualTo(BERLIN);
    }

    @Test
    @DisplayName("Тест должен выдать ошибку из-за отсутствия города")
    void shouldReturnThrowableWhenCityIsNotFound() {
        when(geocodingProvider.search("Prague")).thenReturn(List.of());

        assertThatThrownBy(() -> geocodingService.resolveLocation("Prague"))
                .isInstanceOf(CityNotFoundException.class)
                .hasMessage("City 'Prague' was not found");
    }

    @Test
    @DisplayName("Тест проверяет доступен ли внешний поставщик")
    void shouldPropagateProviderUnavailableException() {
        var exception = new ProviderUnavailableException("Open-Meteo Geocoding request failed");

        when(geocodingProvider.search("Berlin")).thenThrow(exception);

        assertThatThrownBy(() -> geocodingService.resolveLocation("Berlin"))
                .isInstanceOf(
                        ProviderUnavailableException.class
                )
                .isSameAs(exception);
    }

    @Test
    @DisplayName("Тест проверяет отклонение некорректных данных")
    void shouldRejectInvalidCityNames() {

        assertThatThrownBy(() ->
                geocodingService.resolveLocation(null)
        ).isExactlyInstanceOf(InvalidCityException.class)
                .hasMessage(CityNameRules.ERROR_MESSAGE);

        assertThatThrownBy(() ->
                geocodingService.resolveLocation("   ")
        ).isExactlyInstanceOf(InvalidCityException.class)
                .hasMessage(CityNameRules.ERROR_MESSAGE);

        assertThatThrownBy(() ->
                geocodingService.resolveLocation("A")
        ).isExactlyInstanceOf(InvalidCityException.class)
                .hasMessage(CityNameRules.ERROR_MESSAGE);

        assertThatThrownBy(() ->
                geocodingService.resolveLocation("A".repeat(101))
        ).isExactlyInstanceOf(InvalidCityException.class)
                .hasMessage(CityNameRules.ERROR_MESSAGE);

        verifyNoInteractions(geocodingProvider);
    }

    @Test
    @DisplayName("Тест должен правильно определить город независимо от написания")
    void shouldPreferExactMatchIgnoringCase() {
        when(geocodingProvider.search("bErLiN"))
                .thenReturn(List.of(BERN, BERLIN));

        Location result =
                geocodingService.resolveLocation("bErLiN");

        assertThat(result).isSameAs(BERLIN);

        verify(geocodingProvider).search("bErLiN");
    }
}
