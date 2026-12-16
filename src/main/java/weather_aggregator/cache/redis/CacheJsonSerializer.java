package weather_aggregator.cache.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.exception.InvalidCacheEntryException;

import java.util.Objects;

@Component
@RequiredArgsConstructor
public class CacheJsonSerializer {
    private final JsonMapper jsonMapper;

    public String serialize(CacheEntry<?> entry) {

        Objects.requireNonNull(
                entry,
                "Cache entry must not be null"
        );

        return jsonMapper.writeValueAsString(entry);
    }

    public <T> CacheEntry<T> deserialize(
            String json,
            TypeReference<CacheEntry<T>> type
    ) {

        Objects.requireNonNull(json, "JSON must not be null");
        Objects.requireNonNull(type, "Type must not be null");

        CacheEntry<T> entry = jsonMapper.readValue(json, type);

        if (entry == null) {
            throw new InvalidCacheEntryException(
                    "Deserialized cache entry must not be null"
            );
        }

        return entry;
    }
}
