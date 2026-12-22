package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.domain.Prediction;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Stores the predictions in PostgreSQL. */
@Repository
class JpaPredictionRepository implements PredictionRepository {

    private final EntityManager entityManager;

    JpaPredictionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public boolean exists(String matchId) {
        return entityManager.find(PredictionEntity.class, matchId) != null;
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
}
