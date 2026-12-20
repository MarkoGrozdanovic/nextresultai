package com.nextresultai.ingestion.application.port;

import com.nextresultai.events.MatchSnapshot;
import java.util.Optional;
import java.util.Set;

/** Remembers the last published state of each match and which matches were live. */
public interface MatchStateStore {

    Optional<MatchSnapshot> findSnapshot(String matchId);

    void saveSnapshot(MatchSnapshot snapshot);

    /** Returns the ids of the matches that were live at the last poll. */
    Set<String> findLiveMatchIds();

    void addLiveMatch(String matchId);

    void removeLiveMatch(String matchId);
}
