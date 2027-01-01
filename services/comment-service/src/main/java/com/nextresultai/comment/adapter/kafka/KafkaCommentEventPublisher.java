package com.nextresultai.comment.adapter.kafka;

import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.CommentEventType;
import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import java.util.concurrent.CompletionException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Sends new and deleted comments to Kafka as JSON, with the match id as the key. */
@Component
class KafkaCommentEventPublisher implements CommentEventPublisher {

    private final KafkaTemplate<String, String> kafka;

    KafkaCommentEventPublisher(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    /** Waits for the broker, at the longest until the delivery timeout of the producer. */
    @Override
    public void publish(Comment comment) {
        String json = EventJson.commentToJson(toEvent(comment));
        try {
            kafka.send(Topics.COMMENT_EVENTS, comment.matchId(), json).join();
        } catch (KafkaException | CompletionException e) {
            throw new PublishingFailedException(e);
        }
    }

    private static CommentEvent toEvent(Comment comment) {
        boolean deleted = comment.isDeleted();
        return new CommentEvent(
                CommentEvent.CURRENT_VERSION,
                deleted ? CommentEventType.COMMENT_DELETED : CommentEventType.COMMENT_CREATED,
                deleted ? comment.deletedAt() : comment.createdAt(),
                comment.id(),
                comment.matchId(),
                comment.authorId(),
                comment.authorName(),
                deleted ? null : comment.text(),
                comment.createdAt());
    }
}
