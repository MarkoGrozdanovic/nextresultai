package com.nextresultai.comment.adapter.web;

import com.nextresultai.comment.domain.Comment;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** A comment as the API shows it. */
record CommentResponse(
        long id,
        String matchId,
        Author author,
        @Schema(description = "Plain text, never HTML. Null if the comment is deleted",
                types = {"string", "null"})
        String text,
        Instant createdAt,
        boolean deleted) {

    /**
     * @param id   id in Keycloak, equal to {@code sub} in the token of the author
     * @param name name when the comment was written
     */
    record Author(String id, String name) {
    }

    static CommentResponse from(Comment comment) {
        return new CommentResponse(
                comment.id(),
                comment.matchId(),
                new Author(comment.authorId(), comment.authorName()),
                comment.isDeleted() ? null : comment.text(),
                comment.createdAt(),
                comment.isDeleted());
    }
}
