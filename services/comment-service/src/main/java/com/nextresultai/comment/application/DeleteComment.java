package com.nextresultai.comment.application;

import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.User;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Use case: the author or an administrator deletes a comment. Deleting it again changes nothing.
 *
 * <p>The caller must provide the transaction, as in {@link PostComment}.
 */
public class DeleteComment {

    private final CommentRepository comments;
    private final CommentEventPublisher publisher;
    private final Clock clock;

    public DeleteComment(
            CommentRepository comments, CommentEventPublisher publisher, Clock clock) {
        this.comments = comments;
        this.publisher = publisher;
        this.clock = clock;
    }

    public void delete(long id, User user) {
        Comment comment = comments.findById(id)
                .orElseThrow(() -> new CommentNotFoundException(id));
        if (!comment.canBeDeletedBy(user)) {
            throw new DeletionForbiddenException();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        // Of two requests at the same time, only one gets true, so there is only one event.
        if (comments.markDeleted(id, now)) {
            publisher.publish(comment.asDeleted(now));
        }
    }
}
