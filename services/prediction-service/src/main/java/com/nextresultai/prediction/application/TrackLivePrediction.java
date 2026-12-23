package com.nextresultai.prediction.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.prediction.application.port.PredictionEventPublisher;
import com.nextresultai.prediction.application.port.PredictionSnapshotRepository;
import com.nextresultai.prediction.domain.LiveForecast;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.PredictionSnapshot;

/**
 * Use case: recompute the prediction of a match in play, and keep and publish it if it changed
 * enough. {@link PredictionSnapshot#isWorthStoringAfter} decides that.
 *
 * <p>The caller must provide the transaction. The snapshot is published before the commit, so a
 * failed publish also rolls back the row, and the retry does both again. A consumer can therefore
 * receive a snapshot twice, but never misses a stored one.
 */
public class TrackLivePrediction {

    private final PredictionSnapshotRepository snapshots;
    private final PredictionEventPublisher publisher;

    public TrackLivePrediction(
            PredictionSnapshotRepository snapshots, PredictionEventPublisher publisher) {
        this.snapshots = snapshots;
        this.publisher = publisher;
    }

    public void update(Prediction preMatch, MatchEvent event) {
        LiveForecast.of(preMatch.forecast(), event.match())
                .map(forecast -> new PredictionSnapshot(
                        preMatch.matchId(), event.occurredAt(), event.type(), forecast))
                .filter(this::isWorthStoring)
                .ifPresent(snapshot -> {
                    snapshots.add(snapshot);
                    publisher.publish(snapshot);
                });
    }

    private boolean isWorthStoring(PredictionSnapshot snapshot) {
        return snapshots.findLatest(snapshot.matchId())
                .map(snapshot::isWorthStoringAfter)
                .orElse(true);
    }
}
