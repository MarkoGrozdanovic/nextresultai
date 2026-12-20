package com.nextresultai.match.application.port;

/** Short-lived copies of stored matches, used to answer reads faster. */
public interface MatchCache {

    /**
     * Removes the copy of a match once the current transaction has committed. A rollback removes
     * nothing. A failure of the cache is never thrown, because the match is already stored.
     */
    void evictAfterCommit(String matchId);
}
