package com.nextresultai.comment.application.port;

import com.nextresultai.comment.domain.Comment;

/** Tells other services about a new or deleted comment. */
public interface CommentEventPublisher {

    /**
     * Returns when the event is safely published.
     *
     * @throws PublishingFailedException if it is not
     */
    void publish(Comment comment);

    class PublishingFailedException extends RuntimeException {

        public PublishingFailedException(Throwable cause) {
            super("Could not publish the comment event", cause);
        }
    }
}
