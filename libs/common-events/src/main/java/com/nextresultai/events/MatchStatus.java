package com.nextresultai.events;

/** The stage a match is in. */
public enum MatchStatus {
    SCHEDULED,
    LIVE,
    HALFTIME,
    FINISHED,
    POSTPONED,
    CANCELLED;

    /**
     * Tells whether the match has started and is not over yet. The halftime break counts as in
     * play.
     */
    public boolean isInPlay() {
        return switch (this) {
            case LIVE, HALFTIME -> true;
            case SCHEDULED, FINISHED, POSTPONED, CANCELLED -> false;
        };
    }
}
