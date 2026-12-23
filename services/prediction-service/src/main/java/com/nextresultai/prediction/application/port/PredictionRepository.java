package com.nextresultai.prediction.application.port;

import com.nextresultai.prediction.domain.Prediction;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Stores the predictions. A prediction is never changed once it is saved. */
public interface PredictionRepository {

    /** Inserts a new prediction. Fails if the match already has one. */
    void add(Prediction prediction);

    Optional<Prediction> findById(String matchId);

    /** The predictions of the given matches, in any order. Unknown ids are left out. */
    List<Prediction> findAll(Collection<String> matchIds);
}
