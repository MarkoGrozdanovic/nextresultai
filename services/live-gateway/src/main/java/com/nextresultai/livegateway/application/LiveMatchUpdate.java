package com.nextresultai.livegateway.application;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import java.time.Instant;

/**
 * What a browser receives when a match changes. It carries the full state to display, so a browser
 * never needs an earlier update to understand this one.
 *
 * @param homeScore score of the home team, or {@code null} if there is no score yet
 * @param awayScore score of the away team, or {@code null} if there is no score yet
 * @param clock     match clock as display text, for example {@code "67'"}, or {@code null}
 */
public record LiveMatchUpdate(
        String matchId,
        MatchEventType type,
        Sport sport,
        String league,
        String homeTeam,
        String awayTeam,
        Integer homeScore,
        Integer awayScore,
        MatchStatus status,
        String clock,
        Instant occurredAt) {
}
