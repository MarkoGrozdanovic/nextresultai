package com.nextresultai.prediction.application.port;

import com.nextresultai.prediction.domain.PredictionSnapshot;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Stores the timelines of the live predictions. A snapshot is never changed. */
public interface PredictionSnapshotRepository {

    /** Inserts a snapshot. Fails if the match already has one with the same time. */
    void add(PredictionSnapshot snapshot);

    Optional<PredictionSnapshot> findLatest(String matchId);

    /** The latest snapshot of each given match, in any order. Matches without one are left out. */
    List<PredictionSnapshot> findLatestOfEach(Collection<String> matchIds);

    /** All snapshots of the match, oldest first. */
    List<PredictionSnapshot> findTimeline(String matchId);
}
