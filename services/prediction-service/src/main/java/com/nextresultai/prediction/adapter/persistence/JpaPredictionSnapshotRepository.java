package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.prediction.application.port.PredictionSnapshotRepository;
import com.nextresultai.prediction.domain.PredictionSnapshot;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Stores the prediction snapshots in PostgreSQL. */
@Repository
class JpaPredictionSnapshotRepository implements PredictionSnapshotRepository {

    private final EntityManager entityManager;

    JpaPredictionSnapshotRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(PredictionSnapshot snapshot) {
        entityManager.persist(PredictionSnapshotEntity.fromDomain(snapshot));
    }

    @Override
    public Optional<PredictionSnapshot> findLatest(String matchId) {
        return entityManager.createQuery("""
                        select s from PredictionSnapshotEntity s
                        where s.matchId = :matchId
                        order by s.occurredAt desc
                        """, PredictionSnapshotEntity.class)
                .setParameter("matchId", matchId)
                .setMaxResults(1)
                .getResultList().stream()
                .findFirst()
                .map(PredictionSnapshotEntity::toDomain);
    }

    /** The unique index on match and time finds each latest row without reading the timelines. */
    @Override
    public List<PredictionSnapshot> findLatestOfEach(Collection<String> matchIds) {
        return entityManager.createQuery("""
                        select s from PredictionSnapshotEntity s
                        where s.matchId in :matchIds
                        and s.occurredAt = (
                            select max(other.occurredAt) from PredictionSnapshotEntity other
                            where other.matchId = s.matchId)
                        """, PredictionSnapshotEntity.class)
                .setParameter("matchIds", matchIds)
                .getResultList().stream()
                .map(PredictionSnapshotEntity::toDomain)
                .toList();
    }

    @Override
    public List<PredictionSnapshot> findTimeline(String matchId) {
        return entityManager.createQuery("""
                        select s from PredictionSnapshotEntity s
                        where s.matchId = :matchId
                        order by s.occurredAt
                        """, PredictionSnapshotEntity.class)
                .setParameter("matchId", matchId)
                .getResultList().stream()
                .map(PredictionSnapshotEntity::toDomain)
                .toList();
    }
}
