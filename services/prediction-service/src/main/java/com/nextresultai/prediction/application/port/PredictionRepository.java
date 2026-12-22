package com.nextresultai.prediction.application.port;

import com.nextresultai.prediction.domain.Prediction;
import java.util.Optional;

/** Stores the predictions. A prediction is never changed once it is saved. */
public interface PredictionRepository {

    boolean exists(String matchId);

    /** Inserts a new prediction. Fails if the match already has one. */
    void add(Prediction prediction);

    Optional<Prediction> findById(String matchId);
}
