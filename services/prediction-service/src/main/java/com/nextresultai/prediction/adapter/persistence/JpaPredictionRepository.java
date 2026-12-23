package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.domain.Prediction;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Stores the predictions in PostgreSQL. */
@Repository
class JpaPredictionRepository implements PredictionRepository {

    private final EntityManager entityManager;

    JpaPredictionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Persist, not merge: a second prediction of the same match fails on the primary key. */
    @Override
    public void add(Prediction prediction) {
        entityManager.persist(PredictionEntity.fromDomain(prediction));
    }

    @Override
    public Optional<Prediction> findById(String matchId) {
        return Optional.ofNullable(entityManager.find(PredictionEntity.class, matchId))
                .map(PredictionEntity::toDomain);
    }

    @Override
    public List<Prediction> findAll(Collection<String> matchIds) {
        return entityManager.createQuery("""
                        select p from PredictionEntity p
                        where p.matchId in :matchIds
                        """, PredictionEntity.class)
                .setParameter("matchIds", matchIds)
                .getResultList().stream()
                .map(PredictionEntity::toDomain)
                .toList();
    }
}
