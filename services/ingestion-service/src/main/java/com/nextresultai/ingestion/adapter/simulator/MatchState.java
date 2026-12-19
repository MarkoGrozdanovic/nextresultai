package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.events.MatchStatus;

/** The part of a simulated match that changes while it is played. */
record MatchState(int homeScore, int awayScore, MatchStatus status, String clock) {
}
