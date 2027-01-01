package com.nextresultai.comment.adapter.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the script in a real Redis. */
@Testcontainers
class RedisCommentRateLimiterTest {

    private static final int LIMIT = 5;
    private static final Duration MINUTE = Duration.ofMinutes(1);

    // The same image as in docker-compose.yml.
    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:8.12.2-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;

    private final RedisCommentRateLimiter limiter = new RedisCommentRateLimiter(redis);
    private final String user = UUID.randomUUID().toString();

    @BeforeAll
    static void connect() {
        connections = connectTo(REDIS.getHost(), REDIS.getFirstMappedPort());
        redis = new StringRedisTemplate(connections);
    }

    @AfterAll
    static void disconnect() {
        connections.destroy();
    }

    @Test
    void refusesTheSixthCommentAndTellsHowLongToWait() {
        for (int i = 0; i < LIMIT; i++) {
            assertThat(limiter.tryAcquire(user, LIMIT, MINUTE)).isEmpty();
        }

        assertThat(limiter.tryAcquire(user, LIMIT, MINUTE)).hasValueSatisfying(wait ->
                assertThat(wait).isBetween(Duration.ofSeconds(30), MINUTE));
    }

    @Test
    void countsEachUserAlone() {
        for (int i = 0; i < LIMIT; i++) {
            limiter.tryAcquire(user, LIMIT, MINUTE);
        }

        assertThat(limiter.tryAcquire("another-" + user, LIMIT, MINUTE)).isEmpty();
    }

    @Test
    void allowsExactlyTheLimitAtTheSameTime() {
        long allowed = IntStream.range(0, 50).parallel()
                .filter(i -> limiter.tryAcquire(user, LIMIT, MINUTE).isEmpty())
                .count();

        assertThat(allowed).isEqualTo(LIMIT);
    }

    /** A refused comment must not count, or a user who keeps trying would wait forever. */
    @Test
    void allowsTheNextCommentWhenTheOldestLeavesTheWindow() {
        Duration window = Duration.ofSeconds(1);
        limiter.tryAcquire(user, 1, window);

        await().atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(50))
                .until(() -> limiter.tryAcquire(user, 1, window).isEmpty());
    }

    @Test
    void forgetsAUserAfterTheWindow() {
        limiter.tryAcquire(user, LIMIT, MINUTE);

        assertThat(redis.getExpire(RedisCommentRateLimiter.KEY_PREFIX + user)).isBetween(1L, 60L);
    }

    @Test
    void allowsEveryCommentWhenRedisIsDown() {
        // Nothing listens on port 1.
        LettuceConnectionFactory nowhere = connectTo("localhost", 1);
        try {
            RedisCommentRateLimiter withoutRedis =
                    new RedisCommentRateLimiter(new StringRedisTemplate(nowhere));

            for (int i = 0; i <= LIMIT; i++) {
                assertThat(withoutRedis.tryAcquire(user, LIMIT, MINUTE)).isEmpty();
            }
        } finally {
            nowhere.destroy();
        }
    }

    private static LettuceConnectionFactory connectTo(String host, int port) {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(host, port),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(2)).build());
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }
}
