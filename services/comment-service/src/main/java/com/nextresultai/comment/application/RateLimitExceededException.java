package com.nextresultai.comment.application;

import java.time.Duration;

/** The user wrote too many comments in a short time. */
public class RateLimitExceededException extends RuntimeException {

    private final Duration retryAfter;

    public RateLimitExceededException(Duration retryAfter) {
        super("At most " + PostComment.LIMIT + " comments per minute are allowed");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
