package com.nextresultai.ingestion.application.port;

import com.nextresultai.events.MatchSnapshot;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Source of match data. Every match id starts with the prefix of the provider. */
public interface SportsDataProvider {

    /** Returns all matches that are in play now. */
    List<MatchSnapshot> fetchLiveMatches();

    /** Returns the known matches that kick off on the given day, in UTC. */
    List<MatchSnapshot> fetchFixtures(LocalDate date);

    /** Returns the current state of a match, or empty if the provider does not know it. */
    Optional<MatchSnapshot> fetchMatch(String matchId);
}
