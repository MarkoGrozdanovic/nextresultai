package com.nextresultai.comment.application;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MATCH;
import static com.nextresultai.comment.TestComments.NOW;
import static com.nextresultai.comment.TestComments.comment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentRateLimiter;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.InvalidInputException;
import com.nextresultai.comment.domain.NewComment;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class PostCommentTest {

    private final CommentRepository comments = mock();
    private final CommentRateLimiter rateLimiter = mock();
    private final CommentEventPublisher publisher = mock();
    // PostgreSQL would cut off the 789 nanoseconds.
    private final PostComment postComment = new PostComment(comments, rateLimiter, publisher,
            Clock.fixed(NOW.plusNanos(123_456_789), ZoneOffset.UTC));

    @BeforeEach
    void allow() {
        when(rateLimiter.tryAcquire(FAN.id(), 5, Duration.ofMinutes(1)))
                .thenReturn(Optional.empty());
    }

    @Test
    void storesTheCommentAndThenPublishesIt() {
        NewComment expected =
                new NewComment(MATCH, FAN, "What a goal!", NOW.plusNanos(123_456_000));
        Comment stored = comment(1, FAN);
        when(comments.add(expected)).thenReturn(stored);

        assertThat(postComment.post(MATCH, " What a goal! ", FAN)).isEqualTo(stored);

        InOrder order = inOrder(comments, publisher);
        order.verify(comments).add(expected);
        order.verify(publisher).publish(stored);
    }

    @Test
    void refusesACommentOverTheLimit() {
        when(rateLimiter.tryAcquire(any(), anyInt(), any()))
                .thenReturn(Optional.of(Duration.ofSeconds(12)));

        assertThatExceptionOfType(RateLimitExceededException.class)
                .isThrownBy(() -> postComment.post(MATCH, "Sixth", FAN))
                .satisfies(e -> assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(12)));
        verifyNoInteractions(comments, publisher);
    }

    @Test
    void anInvalidCommentDoesNotCountForTheLimit() {
        assertThatExceptionOfType(InvalidInputException.class)
                .isThrownBy(() -> postComment.post(MATCH, " ", FAN));
        verifyNoInteractions(rateLimiter, comments, publisher);
    }
}
