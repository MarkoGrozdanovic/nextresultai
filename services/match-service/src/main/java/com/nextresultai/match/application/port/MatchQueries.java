package com.nextresultai.match.application.port;

import com.nextresultai.events.Sport;
import com.nextresultai.match.domain.Match;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Reads matches for display. In both lists, a {@code null} sport means all sports. */
public interface MatchQueries {

    /** Finds the matches that are stored as in play, sorted by league and then by kickoff. */
    List<Match> findInPlay(Sport sport);

    /** Finds the matches that start in the given period, sorted by kickoff. */
    List<Match> findByKickoffBetween(Instant fromInclusive, Instant toExclusive, Sport sport);

    Optional<Match> findById(String matchId);
}
