package com.nextresultai.ingestion.application;

import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class InMemoryMatchStateStore implements MatchStateStore {

    final Map<String, MatchSnapshot> snapshots = new HashMap<>();
    final Set<String> liveMatchIds = new HashSet<>();
    Instant caughtUpUntil;

    @Override
    public Optional<MatchSnapshot> findSnapshot(String matchId) {
        return Optional.ofNullable(snapshots.get(matchId));
    }

    @Override
    public void saveSnapshot(MatchSnapshot snapshot) {
        snapshots.put(snapshot.matchId(), snapshot);
    }

    @Override
    public Set<String> findLiveMatchIds() {
        return Set.copyOf(liveMatchIds);
    }

    @Override
    public void addLiveMatch(String matchId) {
        liveMatchIds.add(matchId);
    }

    @Override
    public void removeLiveMatch(String matchId) {
        liveMatchIds.remove(matchId);
    }

    @Override
    public Optional<Instant> findCaughtUpUntil() {
        return Optional.ofNullable(caughtUpUntil);
    }

    @Override
    public void saveCaughtUpUntil(Instant time) {
        caughtUpUntil = time;
    }
}
