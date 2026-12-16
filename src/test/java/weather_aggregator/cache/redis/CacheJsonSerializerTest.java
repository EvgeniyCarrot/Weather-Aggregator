package weather_aggregator.cache.redis;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.model.Location;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CacheJsonSerializerTest {

    private final CacheJsonSerializer serializer =
            new CacheJsonSerializer(
                    JsonMapper.builder().build()
            );

    @Test
    @DisplayName("Сериализация и десериализация списка локаций")
    void shouldSerializeAndDeserializeLocations() {

        Location location = new Location(
                "Berlin",
                "Germany",
                52.52437,
                13.41053
        );

        CacheEntry<List<Location>> original =
                new CacheEntry<>(
                        List.of(location),
                        Instant.parse("2026-12-16T12:00:00Z")
                );

        String json = serializer.serialize(original);

        CacheEntry<List<Location>> restored =
                serializer.deserialize(
                        json,
                        new TypeReference<CacheEntry<List<Location>>>() {}
                );

        assertThat(restored).isEqualTo(original);

        assertThat(restored.data())
                .containsExactly(location);

        assertThat(restored.cachedAt())
                .isEqualTo(original.cachedAt());
    }
}
