package com.nextresultai.comment.application;

import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentRateLimiter;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.MatchId;
import com.nextresultai.comment.domain.NewComment;
import com.nextresultai.comment.domain.User;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;

/**
 * Use case: a user writes a comment on a match.
 *
 * <p>The caller must provide the transaction. The event is published before the commit, so a failed
 * publish also rolls back the comment.
 */
public class PostComment {

    static final int LIMIT = 5;
    static final Duration WINDOW = Duration.ofMinutes(1);

    private final CommentRepository comments;
    private final CommentRateLimiter rateLimiter;
    private final CommentEventPublisher publisher;
    private final Clock clock;

    public PostComment(CommentRepository comments, CommentRateLimiter rateLimiter,
            CommentEventPublisher publisher, Clock clock) {
        this.comments = comments;
        this.rateLimiter = rateLimiter;
        this.publisher = publisher;
        this.clock = clock;
    }

    /** An invalid comment does not count for the rate limit. */
    public Comment post(MatchId matchId, String text, User author) {
        // PostgreSQL stores microseconds. Without this, the event would have a different time.
        NewComment comment = new NewComment(
                matchId, author, text, clock.instant().truncatedTo(ChronoUnit.MICROS));
        rateLimiter.tryAcquire(author.id(), LIMIT, WINDOW).ifPresent(wait -> {
            throw new RateLimitExceededException(wait);
        });
        Comment stored = comments.add(comment);
        publisher.publish(stored);
        return stored;
    }
}
