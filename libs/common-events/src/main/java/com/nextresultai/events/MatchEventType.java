package com.nextresultai.events;

/** The reason why a {@link MatchEvent} was published. */
public enum MatchEventType {
    MATCH_SCHEDULED,
    MATCH_RESCHEDULED,
    MATCH_CANCELLED,
    MATCH_STARTED,
    SCORE_CHANGED,
    STATUS_CHANGED,
    CLOCK_UPDATED,
    MATCH_FINISHED
}
