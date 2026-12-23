package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.domain.ModelParameters.BASKETBALL_PERIODS;
import static com.nextresultai.prediction.domain.ModelParameters.FOOTBALL_ADDED_MINUTES;
import static com.nextresultai.prediction.domain.ModelParameters.FOOTBALL_MINUTES;
import static com.nextresultai.prediction.domain.ModelParameters.FOOTBALL_MIN_MINUTES_LEFT;

import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the display clock of a match as the share of the playing time that is still to come, from
 * 1 at the start towards 0 at the end. The result is empty for a missing or unknown clock.
 */
public final class GameClock {

    /** The clock of the halftime break, in both sports. */
    public static final String HALFTIME = "HT";

    private static final double HALF = 0.5;

    /** For example {@code 67'} or, in stoppage time, {@code 90+4'}. */
    private static final Pattern FOOTBALL = Pattern.compile("(\\d{1,3})(?:\\+(\\d{1,2}))?'");

    /** Time left in a period, for example {@code Q2 02:18}, {@code OT 04:10} or {@code OT2 00:30}. */
    private static final Pattern BASKETBALL =
            Pattern.compile("(?:Q([1-4])|OT\\d*) (\\d{1,2}):([0-5]\\d)");

    private GameClock() {
    }

    /**
     * The playing time is the regular time plus the added time expected at the end. {@code 90+1'}
     * is one minute into that added time. A clock means that the match is still in play, so at least
     * {@link ModelParameters#FOOTBALL_MIN_MINUTES_LEFT} is always left. Added time of the first half
     * does not count: {@code 45+2'} is minute 45, like halftime.
     */
    public static OptionalDouble footballRemainingShare(String clock) {
        if (HALFTIME.equals(clock)) {
            return footballShareAfter(FOOTBALL_MINUTES / 2);
        }
        Matcher matcher = FOOTBALL.matcher(clock == null ? "" : clock);
        if (!matcher.matches()) {
            return OptionalDouble.empty();
        }
        int minute = Integer.parseInt(matcher.group(1));
        if (minute == FOOTBALL_MINUTES && matcher.group(2) != null) {
            minute += Integer.parseInt(matcher.group(2));
        }
        return footballShareAfter(minute);
    }

    private static OptionalDouble footballShareAfter(int minute) {
        int playingTime = FOOTBALL_MINUTES + FOOTBALL_ADDED_MINUTES;
        int minutesLeft = Math.max(FOOTBALL_MIN_MINUTES_LEFT, playingTime - minute);
        return OptionalDouble.of(minutesLeft / (double) playingTime);
    }

    /**
     * The playing time is the regular time. In overtime, the time left is still measured against
     * it.
     */
    public static OptionalDouble basketballRemainingShare(String clock, int periodMinutes) {
        if (HALFTIME.equals(clock)) {
            return OptionalDouble.of(HALF);
        }
        Matcher matcher = BASKETBALL.matcher(clock == null ? "" : clock);
        if (!matcher.matches()) {
            return OptionalDouble.empty();
        }
        int periodSeconds = periodMinutes * 60;
        int secondsLeft = Math.min(periodSeconds,
                Integer.parseInt(matcher.group(2)) * 60 + Integer.parseInt(matcher.group(3)));
        int periodsLeft = matcher.group(1) == null
                ? 0 : BASKETBALL_PERIODS - Integer.parseInt(matcher.group(1));
        return OptionalDouble.of((periodsLeft * periodSeconds + secondsLeft)
                / (double) (BASKETBALL_PERIODS * periodSeconds));
    }
}
