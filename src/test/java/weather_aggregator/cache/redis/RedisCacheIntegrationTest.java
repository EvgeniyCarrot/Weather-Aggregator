package weather_aggregator.cache.redis;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.core.type.TypeReference;

import weather_aggregator.IntegrationTest;
import weather_aggregator.cache.GeocodingCache;
import weather_aggregator.cache.key.CacheKeyFactory;
import weather_aggregator.cache.model.CacheEntry;
import weather_aggregator.cache.policy.CachePolicy;
import weather_aggregator.config.CacheProperties;
import weather_aggregator.model.Location;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Testcontainers(disabledWithoutDocker = true)
class RedisCacheIntegrationTest {

    @Container
    static final GenericContainer<?> redis =
            new GenericContainer<>(
                    DockerImageName.parse("redis:7.4-alpine")
            ).withExposedPorts(6379);

    @DynamicPropertySource
    static void configureRedis(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "spring.data.redis.host",
                redis::getHost
        );

        registry.add(
                "spring.data.redis.port",
                () -> redis.getMappedPort(6379)
        );
    }

    @Autowired
    private GeocodingCache geocodingCache;

    @Autowired
    private RedisCacheStorage storage;

    @Autowired
    private CacheKeyFactory keyFactory;

    @Autowired
    private CacheProperties properties;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("Сохранение и получение географических данных")
    void shouldSaveAndRetrieveLocations() {

        String city = "Berlin";

        Location location = new Location(
                "Berlin",
                "Germany",
                52.52437,
                13.41053
        );

        try {
            geocodingCache.save(city, List.of(location));

            var result = geocodingCache.find(city);

            assertThat(result).isPresent();

            assertThat(result.orElseThrow().data())
                    .containsExactly(location);

            assertThat(result.orElseThrow().cachedAt())
                    .isNotNull();

        } finally {
            geocodingCache.evict(city);
        }
    }

    @Test
    @DisplayName("Установка Hard TTL при сохранении локаций")
    void shouldSetGeocodingHardTtl() {

        String city = "London";

        Location location = new Location(
                "London",
                "United Kingdom",
                51.5072,
                -0.1276
        );

        String key = keyFactory.geocoding(city);

        long expectedTtl = properties.geocoding()
                .hardTtl()
                .toMillis();

        try {
            geocodingCache.save(city, List.of(location));

            Long actualTtl = redisTemplate.getExpire(
                    key,
                    TimeUnit.MILLISECONDS
            );

            assertThat(actualTtl)
                    .isNotNull()
                    .isPositive()
                    .isBetween(
                            expectedTtl - 5000,
                            expectedTtl
                    );

        } finally {
            geocodingCache.evict(city);
        }
    }

    @Test
    @DisplayName("Пустые результаты геокодирования не кэшируются")
    void shouldNotCacheEmptyLocations() {

        String city = "UnknownCity";

        geocodingCache.save(city, List.of());

        String key = keyFactory.geocoding(city);

        assertThat(redisTemplate.hasKey(key))
                .isFalse();
    }

    @Test
    @DisplayName("Поврежденная запись игнорируется")
    void shouldIgnoreCorruptedCacheEntry() {

        String city = "Paris";

        String key = keyFactory.geocoding(city);

        try {
            redisTemplate.opsForValue().set(
                    key,
                    "{invalid-json",
                    Duration.ofMinutes(1)
            );

            assertThat(geocodingCache.find(city))
                    .isEmpty();

        } finally {
            redisTemplate.delete(key);
        }
    }

    @Test
    @DisplayName("Удаление сохраненной записи")
    void shouldEvictCachedLocations() {

        String city = "Madrid";

        Location location = new Location(
                "Madrid",
                "Spain",
                40.4168,
                -3.7038
        );

        geocodingCache.save(city, List.of(location));

        assertThat(geocodingCache.find(city))
                .isPresent();

        geocodingCache.evict(city);

        assertThat(geocodingCache.find(city))
                .isEmpty();
    }

    @Test
    @DisplayName("Сохранение записи с политикой погодного кэша")
    void shouldUseWeatherExpirationPolicy() {

        String key = "test:weather:" + UUID.randomUUID();

        CachePolicy policy = properties.weather();

        try {
            storage.save(key, "Berlin", policy);

            var result = storage.find(
                    key,
                    new TypeReference<CacheEntry<String>>() {},
                    policy
            );

            assertThat(result).isPresent();

            assertThat(result.orElseThrow().data())
                    .isEqualTo("Berlin");

            Long ttl = redisTemplate.getExpire(
                    key,
                    TimeUnit.MILLISECONDS
            );

            assertThat(ttl).isBetween(
                    policy.hardTtl().toMillis() - 5000,
                    policy.hardTtl().toMillis()
            );

        } finally {
            redisTemplate.delete(key);
        }
    }
}
