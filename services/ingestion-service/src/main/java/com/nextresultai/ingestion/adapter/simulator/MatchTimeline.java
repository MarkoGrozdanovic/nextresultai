package com.nextresultai.ingestion.adapter.simulator;

/** The complete course of a simulated match, decided before kickoff. */
interface MatchTimeline {

    /**
     * Returns the state of the match at the given time.
     *
     * @param second game time since kickoff in seconds, including breaks, at least 0
     */
    MatchState stateAt(long second);
}
