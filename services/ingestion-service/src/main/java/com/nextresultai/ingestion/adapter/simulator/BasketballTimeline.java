package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.events.MatchStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** A basketball match: four quarters and, if the score is tied, as many overtimes as needed. */
final class BasketballTimeline implements MatchTimeline {

    private static final int QUARTERS = 4;
    private static final long SHORT_BREAK_SECONDS = 2 * 60;
    private static final long HALFTIME_SECONDS = 15 * 60;
    private static final long OVERTIME_SECONDS = 5 * 60;

    private record Period(String label, long start, long length) {

        long end() {
            return start + length;
        }
    }

    private final ScoreSheet baskets = new ScoreSheet();
    private final List<Period> periods = new ArrayList<>();

    BasketballTimeline(RandomGenerator random, int quarterMinutes) {
        long start = 0;
        for (int quarter = 1; quarter <= QUARTERS; quarter++) {
            Period period = play(random, new Period("Q" + quarter, start, quarterMinutes * 60L));
            start = period.end() + (quarter == 2 ? HALFTIME_SECONDS : SHORT_BREAK_SECONDS);
        }
        for (int overtime = 1; baskets.isTied(); overtime++) {
            String label = overtime == 1 ? "OT" : "OT" + overtime;
            Period period = play(random, new Period(label, start, OVERTIME_SECONDS));
            start = period.end() + SHORT_BREAK_SECONDS;
        }
    }

    /** The teams attack in turns, about every 14 seconds. */
    private Period play(RandomGenerator random, Period period) {
        boolean home = random.nextBoolean();
        long second = period.start() + attackSeconds(random);
        while (second < period.end()) {
            int points = attackPoints(random);
            if (points > 0) {
                baskets.add(second, home, points);
            }
            home = !home;
            second += attackSeconds(random);
        }
        periods.add(period);
        return period;
    }

    private static int attackSeconds(RandomGenerator random) {
        return random.nextInt(6, 24);
    }

    /** Gives about 1.1 points per attack. */
    private static int attackPoints(RandomGenerator random) {
        double chance = random.nextDouble();
        if (chance < 0.04) {
            return 1;
        }
        if (chance < 0.38) {
            return 2;
        }
        return chance < 0.50 ? 3 : 0;
    }

    @Override
    public MatchState stateAt(long second) {
        Period current = periods.getFirst();
        for (Period period : periods) {
            if (period.start() <= second) {
                current = period;
            }
        }
        if (second < current.end()) {
            return state(second, MatchStatus.LIVE, clock(current, current.end() - second));
        }
        if (current == periods.getLast()) {
            return state(second, MatchStatus.FINISHED, null);
        }
        // Only the long break has its own status. In a short break the clock stays at 00:00.
        return current.label().equals("Q2")
                ? state(second, MatchStatus.HALFTIME, "HT")
                : state(second, MatchStatus.LIVE, clock(current, 0));
    }

    private MatchState state(long second, MatchStatus status, String clock) {
        return new MatchState(
                baskets.homeScoreAt(second), baskets.awayScoreAt(second), status, clock);
    }

    private static String clock(Period period, long secondsLeft) {
        return "%s %02d:%02d".formatted(period.label(), secondsLeft / 60, secondsLeft % 60);
    }
}
