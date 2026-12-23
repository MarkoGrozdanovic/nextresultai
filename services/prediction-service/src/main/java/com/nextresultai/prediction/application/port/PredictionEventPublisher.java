package com.nextresultai.prediction.application.port;

import com.nextresultai.prediction.domain.PredictionSnapshot;

/** Tells other services about a new live prediction. */
public interface PredictionEventPublisher {

    /** Returns when the snapshot is safely published, and throws an exception if it is not. */
    void publish(PredictionSnapshot snapshot);
}
