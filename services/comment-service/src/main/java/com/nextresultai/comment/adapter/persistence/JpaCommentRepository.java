package com.nextresultai.comment.adapter.persistence;

import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.MatchId;
import com.nextresultai.comment.domain.NewComment;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Stores the comments in PostgreSQL. */
@Repository
class JpaCommentRepository implements CommentRepository {

    private final EntityManager entityManager;

    JpaCommentRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** The database creates the id, so the row is inserted here and not only at the commit. */
    @Override
    public Comment add(NewComment comment) {
        CommentEntity entity = CommentEntity.fromDomain(comment);
        entityManager.persist(entity);
        return entity.toDomain();
    }

    @Override
    public Optional<Comment> findById(long id) {
        return Optional.ofNullable(entityManager.find(CommentEntity.class, id))
                .map(CommentEntity::toDomain);
    }

    @Override
    public List<Comment> findNewest(MatchId matchId, Long beforeId, int limit) {
        return entityManager.createQuery("""
                        select c from CommentEntity c
                        where c.matchId = :matchId and c.id < :beforeId
                        order by c.id desc
                        """, CommentEntity.class)
                .setParameter("matchId", matchId.value())
                .setParameter("beforeId", beforeId == null ? Long.MAX_VALUE : beforeId)
                .setMaxResults(limit)
                .getResultList().stream()
                .map(CommentEntity::toDomain)
                .toList();
    }

    /** One statement, so the database decides which of two requests deletes the comment. */
    @Override
    public boolean markDeleted(long id, Instant deletedAt) {
        return entityManager.createQuery("""
                        update CommentEntity c set c.deletedAt = :deletedAt
                        where c.id = :id and c.deletedAt is null
                        """)
                .setParameter("deletedAt", deletedAt)
                .setParameter("id", id)
                .executeUpdate() == 1;
    }
}
