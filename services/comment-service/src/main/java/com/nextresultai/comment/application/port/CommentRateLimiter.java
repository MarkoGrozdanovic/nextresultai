package com.nextresultai.comment.application.port;

import java.time.Duration;
import java.util.Optional;

/** Counts the comments of each user. */
public interface CommentRateLimiter {

    /**
     * Counts one comment, if the user has written fewer than {@code limit} within the last
     * {@code window}.
     *
     * @return empty if the comment is allowed, otherwise the time until the next one is
     */
    Optional<Duration> tryAcquire(String userId, int limit, Duration window);
}
