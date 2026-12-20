package com.nextresultai.match.application.port;

import com.nextresultai.match.domain.Match;
import java.util.Optional;

/** Stores the matches. Both methods must be called in the same transaction. */
public interface MatchRepository {

    /** Finds a match and locks it until the end of the transaction. */
    Optional<Match> findForUpdate(String matchId);

    /** Inserts or updates the match together with its league and teams. */
    void save(Match match);
}
