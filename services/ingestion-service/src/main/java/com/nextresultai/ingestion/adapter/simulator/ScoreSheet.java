package com.nextresultai.ingestion.adapter.simulator;

import java.util.ArrayList;
import java.util.List;

/** Who scored how many points, and when. */
final class ScoreSheet {

    private record Entry(long second, boolean home, int points) {
    }

    private final List<Entry> entries = new ArrayList<>();

    void add(long second, boolean home, int points) {
        entries.add(new Entry(second, home, points));
    }

    int homeScoreAt(long second) {
        return scoreAt(second, true);
    }

    int awayScoreAt(long second) {
        return scoreAt(second, false);
    }

    boolean isTied() {
        return homeScoreAt(Long.MAX_VALUE) == awayScoreAt(Long.MAX_VALUE);
    }

    private int scoreAt(long second, boolean home) {
        return entries.stream()
                .filter(entry -> entry.home() == home && entry.second() <= second)
                .mapToInt(Entry::points)
                .sum();
    }
}
