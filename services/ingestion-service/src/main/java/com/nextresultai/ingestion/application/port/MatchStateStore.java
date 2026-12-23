package com.nextresultai.ingestion.application.port;

import com.nextresultai.events.MatchSnapshot;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Remembers the last published state of each match, which matches were live and how far the
 * catch-up got.
 */
public interface MatchStateStore {

    Optional<MatchSnapshot> findSnapshot(String matchId);

    void saveSnapshot(MatchSnapshot snapshot);

    /** Returns the ids of the matches that were live at the last poll. */
    Set<String> findLiveMatchIds();

    void addLiveMatch(String matchId);

    void removeLiveMatch(String matchId);

    /** Returns the kickoff time up to which missed matches were published, if there is one. */
    Optional<Instant> findCaughtUpUntil();

    void saveCaughtUpUntil(Instant time);
}
