package com.nextresultai.comment.adapter.redis;

import com.nextresultai.comment.application.port.CommentRateLimiter;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Keeps the times of the last comments of each user in Redis, as a list with the newest first.
 *
 * <p>The window slides: it always ends now. With a counter per clock minute, a user could write
 * twice the limit within seconds, at the end of one minute and at the start of the next.
 *
 * <p>Redis is optional: if it fails, the comment is allowed.
 */
@Component
class RedisCommentRateLimiter implements CommentRateLimiter {

    static final String KEY_PREFIX = "comment:rate:";

    private static final Logger log = LoggerFactory.getLogger(RedisCommentRateLimiter.class);

    /**
     * Redis runs a script as one step, so requests at the same time cannot pass the limit together.
     * It uses the clock of Redis, which is the same for all instances of this service. Returns 0 if
     * the comment is allowed, otherwise the milliseconds to wait.
     */
    private static final RedisScript<Long> ACQUIRE = RedisScript.of("""
            local time = redis.call('TIME')
            local now = time[1] * 1000 + math.floor(time[2] / 1000)
            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local oldest = redis.call('LINDEX', KEYS[1], limit - 1)
            if oldest and now - oldest < window then
                return oldest + window - now
            end
            redis.call('LPUSH', KEYS[1], now)
            redis.call('LTRIM', KEYS[1], 0, limit - 1)
            redis.call('PEXPIRE', KEYS[1], window)
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    RedisCommentRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<Duration> tryAcquire(String userId, int limit, Duration window) {
        try {
            long wait = redis.execute(ACQUIRE, List.of(KEY_PREFIX + userId),
                    String.valueOf(limit), String.valueOf(window.toMillis()));
            return wait == 0 ? Optional.empty() : Optional.of(Duration.ofMillis(wait));
        } catch (RuntimeException e) {
            log.warn("Could not check the rate limit, the comment is allowed: {}", e.toString());
            return Optional.empty();
        }
    }
}
