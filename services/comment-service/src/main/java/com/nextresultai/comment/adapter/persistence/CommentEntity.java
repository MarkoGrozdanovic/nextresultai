package com.nextresultai.comment.adapter.persistence;

import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.NewComment;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Database row of a comment, and its mapping to and from the domain model. */
@Entity
@Table(name = "comments")
class CommentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String matchId;
    private String authorId;
    private String authorName;
    private String text;
    private Instant createdAt;
    private Instant deletedAt;

    /** For JPA only. */
    protected CommentEntity() {
    }

    static CommentEntity fromDomain(NewComment comment) {
        CommentEntity entity = new CommentEntity();
        entity.matchId = comment.matchId().value();
        entity.authorId = comment.author().id();
        entity.authorName = comment.author().name();
        entity.text = comment.text();
        entity.createdAt = comment.createdAt();
        return entity;
    }

    Comment toDomain() {
        return new Comment(id, matchId, authorId, authorName, text, createdAt, deletedAt);
    }
}
