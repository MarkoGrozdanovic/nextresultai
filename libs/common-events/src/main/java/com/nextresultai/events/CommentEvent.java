package com.nextresultai.events;

import java.time.Instant;

/**
 * A new or deleted comment, as sent to {@link Topics#COMMENT_EVENTS}.
 *
 * <p>It is complete, so a consumer needs no earlier events. The same event can arrive twice; the
 * comment id and the type together identify it.
 *
 * @param version    version of the JSON format, at least 1
 * @param type       what happened, required
 * @param occurredAt time when it happened, required
 * @param commentId  id of the comment, positive. A later comment has a higher id
 * @param matchId    id of the match with the provider, for example {@code "sim:7"}, required
 * @param authorId   id of the author in Keycloak, required
 * @param authorName name of the author when the comment was written, required
 * @param text       plain text, never HTML. Required for a new comment, and {@code null} for a
 *                   deleted one, so that a deleted text is not sent again
 * @param createdAt  time when the comment was written, required
 */
public record CommentEvent(
        int version,
        CommentEventType type,
        Instant occurredAt,
        long commentId,
        String matchId,
        String authorId,
        String authorName,
        String text,
        Instant createdAt) {

    /** The format version of newly created events. Increase it only for breaking changes. */
    public static final int CURRENT_VERSION = 1;

    public CommentEvent {
        if (version < 1) {
            throw new IllegalArgumentException("version must be at least 1, but was " + version);
        }
        Require.present(type, "type");
        Require.present(occurredAt, "occurredAt");
        if (commentId < 1) {
            throw new IllegalArgumentException("commentId must be positive, but was " + commentId);
        }
        Require.notBlank(matchId, "matchId");
        Require.notBlank(authorId, "authorId");
        Require.notBlank(authorName, "authorName");
        if (type == CommentEventType.COMMENT_CREATED) {
            Require.notBlank(text, "text");
        } else if (text != null) {
            throw new IllegalArgumentException("text must be null for a deleted comment");
        }
        Require.present(createdAt, "createdAt");
    }
}
