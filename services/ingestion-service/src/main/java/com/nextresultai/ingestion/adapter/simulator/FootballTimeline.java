package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.events.MatchStatus;
import java.util.random.RandomGenerator;

/** A football match: two halves of 45 minutes with stoppage time and a halftime break. */
final class FootballTimeline implements MatchTimeline {

    private static final int HALF_MINUTES = 45;
    private static final int HALFTIME_MINUTES = 15;

    // Together about 2.7 goals per match, with a small home advantage.
    private static final double HOME_GOAL_PER_MINUTE = 0.0155;
    private static final double AWAY_GOAL_PER_MINUTE = 0.0125;

    private final ScoreSheet goals = new ScoreSheet();
    private final int firstHalfEnd;
    private final int secondHalfStart;
    private final int secondHalfEnd;

    FootballTimeline(RandomGenerator random) {
        firstHalfEnd = HALF_MINUTES + random.nextInt(1, 5);
        secondHalfStart = firstHalfEnd + HALFTIME_MINUTES;
        secondHalfEnd = secondHalfStart + HALF_MINUTES + random.nextInt(2, 8);
        addGoals(random, 0, firstHalfEnd);
        addGoals(random, secondHalfStart, secondHalfEnd);
    }

    private void addGoals(RandomGenerator random, int fromMinute, int toMinute) {
        for (int minute = fromMinute; minute < toMinute; minute++) {
            long second = minute * 60L + random.nextInt(60);
            double chance = random.nextDouble();
            if (chance < HOME_GOAL_PER_MINUTE) {
                goals.add(second, true, 1);
            } else if (chance < HOME_GOAL_PER_MINUTE + AWAY_GOAL_PER_MINUTE) {
                goals.add(second, false, 1);
            }
        }
    }

    @Override
    public MatchState stateAt(long second) {
        long minute = second / 60;
        if (minute < firstHalfEnd) {
            return state(second, MatchStatus.LIVE, clock(minute, HALF_MINUTES));
        }
        if (minute < secondHalfStart) {
            return state(second, MatchStatus.HALFTIME, "HT");
        }
        if (minute < secondHalfEnd) {
            long played = HALF_MINUTES + minute - secondHalfStart;
            return state(second, MatchStatus.LIVE, clock(played, 2 * HALF_MINUTES));
        }
        return state(second, MatchStatus.FINISHED, null);
    }

    private MatchState state(long second, MatchStatus status, String clock) {
        return new MatchState(
                goals.homeScoreAt(second), goals.awayScoreAt(second), status, clock);
    }

    /** Football counts the running minute, so the match starts at 1', not 0'. */
    private static String clock(long minutesPlayed, int regularEnd) {
        return minutesPlayed < regularEnd
                ? (minutesPlayed + 1) + "'"
                : regularEnd + "+" + (minutesPlayed - regularEnd + 1) + "'";
    }
}
