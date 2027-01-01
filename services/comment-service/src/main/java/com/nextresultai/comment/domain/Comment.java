package com.nextresultai.comment.domain;

import java.time.Instant;

/**
 * A stored comment on a match.
 *
 * @param id         a later comment has a higher id
 * @param authorName name of the author when the comment was written
 * @param text       plain text, also of a deleted comment. Never show or send it after that
 * @param deletedAt  {@code null} if the comment is not deleted
 */
public record Comment(
        long id,
        String matchId,
        String authorId,
        String authorName,
        String text,
        Instant createdAt,
        Instant deletedAt) {

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Only the author and administrators may delete a comment. */
    public boolean canBeDeletedBy(User user) {
        return user.admin() || authorId.equals(user.id());
    }

    public Comment asDeleted(Instant at) {
        return new Comment(id, matchId, authorId, authorName, text, createdAt, at);
    }
}
