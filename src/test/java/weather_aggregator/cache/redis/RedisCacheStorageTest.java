package weather_aggregator.cache.redis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.policy.CachePolicy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisCacheStorageTest {

    private static final String KEY = "test:weather";

    private static final Instant NOW =
            Instant.parse("2026-12-16T12:00:00Z");

    private static final TypeReference<CacheEntry<String>>
            TYPE = new TypeReference<>() {};

    private final CachePolicy policy = new CachePolicy(
            Duration.ofMinutes(10),
            Duration.ofHours(24)
    );

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private CacheJsonSerializer serializer;

    private RedisCacheStorage storage;

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        serializer = new CacheJsonSerializer(
                JsonMapper.builder().build()
        );

        storage = new RedisCacheStorage(
                redisTemplate,
                serializer,
                clock
        );
    }

    @Test
    @DisplayName("Получение актуальной записи из Redis")
    void shouldReturnFreshEntry() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Berlin",
                NOW.minusSeconds(60)
        );

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn(serializer.serialize(entry));

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).contains(entry);

        verify(valueOperations).get(KEY);
    }

    @Test
    @DisplayName("Отсутствующий ключ возвращает пустой результат")
    void shouldReturnEmptyWhenKeyDoesNotExist() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn(null);

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Устаревшая запись остается доступной")
    void shouldReturnStaleEntry() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Berlin",
                NOW.minus(Duration.ofHours(2))
        );

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn(serializer.serialize(entry));

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).contains(entry);
    }

    @Test
    @DisplayName("Запись с истекшим Hard TTL отбрасывается")
    void shouldIgnoreExpiredEntry() {

        CacheEntry<String> entry = new CacheEntry<>(
                "Berlin",
                NOW.minus(Duration.ofHours(25))
        );

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn(serializer.serialize(entry));

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Поврежденный JSON не приводит к падению приложения")
    void shouldIgnoreCorruptedJson() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn("{invalid-json");

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("JSON null обрабатывается как поврежденная запись")
    void shouldIgnoreJsonNull() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenReturn("null");

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Ошибка подключения к Redis при чтении")
    void shouldReturnEmptyWhenRedisIsUnavailable() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get(KEY))
                .thenThrow(
                        new RedisConnectionFailureException(
                                "Redis unavailable"
                        )
                );

        var result = storage.find(KEY, TYPE, policy);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Запись данных с корректным Hard TTL")
    void shouldSaveEntryWithHardTtl() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        CacheEntry<String> expected =
                new CacheEntry<>("Berlin", NOW);

        storage.save(KEY, "Berlin", policy);

        verify(valueOperations).set(
                KEY,
                serializer.serialize(expected),
                Duration.ofHours(24)
        );
    }

    @Test
    @DisplayName("Ошибка записи в Redis не передается выше")
    void shouldNotThrowWhenRedisWriteFails() {

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        doThrow(new RedisConnectionFailureException(
                "Redis unavailable"
        )).when(valueOperations)
                .set(eq(KEY), anyString(), eq(policy.hardTtl()));

        assertThatCode(() ->
                storage.save(KEY, "Berlin", policy)
        ).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Удаление записи из Redis")
    void shouldEvictEntry() {

        storage.evict(KEY);

        verify(redisTemplate).delete(KEY);
    }

    @Test
    @DisplayName("Ошибка удаления записи не передается выше")
    void shouldNotThrowWhenRedisEvictionFails() {

        when(redisTemplate.delete(KEY))
                .thenThrow(
                        new RedisConnectionFailureException(
                                "Redis unavailable"
                        )
                );

        assertThatCode(() ->
                storage.evict(KEY)
        ).doesNotThrowAnyException();
    }
}
