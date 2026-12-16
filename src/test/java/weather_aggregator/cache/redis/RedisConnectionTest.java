package weather_aggregator.cache.redis;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import weather_aggregator.IntegrationTest;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@EnabledIfEnvironmentVariable(
        named = "RUN_REDIS_TESTS",
        matches = "true"
)
public class RedisConnectionTest {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    @DisplayName("Тест для проверки чтения, записи и удаления данных из Redis")
    void shouldReadSaveAndDeleteDataFromRedis() {
        String key = "test:connection:" + UUID.randomUUID();
        String value = "Berlin";

        try {
            stringRedisTemplate.opsForValue().set(key, value);

            var result = stringRedisTemplate.opsForValue().get(key);

            assertThat(result).isNotNull();
            assertThat(result).isEqualTo(value);

            var deleted = stringRedisTemplate.delete(key);

            assertThat(deleted).isTrue();
            assertThat(stringRedisTemplate.hasKey(key)).isFalse();
            assertThat(stringRedisTemplate.opsForValue().get(key)).isNull();
        }
        finally {
            stringRedisTemplate.delete(key);
        }
    }

    @Test
    @DisplayName("Установка времени жизни ключа в Redis")
    void shouldSetExpirationTime() {

        String key = "test:ttl:" + UUID.randomUUID();
        Duration ttl = Duration.ofMinutes(2);

        try {
            stringRedisTemplate.opsForValue()
                    .set(key, "Berlin", ttl);

            Long remainingTtl = stringRedisTemplate.getExpire(
                    key,
                    TimeUnit.SECONDS
            );

            assertThat(remainingTtl)
                    .isNotNull()
                    .isPositive()
                    .isLessThanOrEqualTo(ttl.toSeconds());

        } finally {
            stringRedisTemplate.delete(key);
        }
    }

    @Test
    @DisplayName("Получение отсутствующего ключа из Redis")
    void shouldReturnNullWhenKeyDoesNotExist() {

        String key = "test:missing:" + UUID.randomUUID();

        String result = stringRedisTemplate.opsForValue()
                .get(key);

        assertThat(result).isNull();
    }
}
