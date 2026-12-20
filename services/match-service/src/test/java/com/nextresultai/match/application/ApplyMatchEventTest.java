package com.nextresultai.match.application;

import static com.nextresultai.match.TestMatchEvents.KICKOFF;
import static com.nextresultai.match.TestMatchEvents.event;
import static com.nextresultai.match.TestMatchEvents.live;
import static com.nextresultai.match.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.match.application.port.MatchRepository;
import com.nextresultai.match.domain.Match;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ApplyMatchEventTest {

    private static final String ID = "sim:7";
    private static final MatchEvent STARTED =
            event(MatchEventType.MATCH_STARTED, KICKOFF, live(ID, 0, 0, "1'"));

    private final RecordingRepository matches = new RecordingRepository();
    private final List<String> evicted = new ArrayList<>();
    private final ApplyMatchEvent applyMatchEvent = new ApplyMatchEvent(matches, evicted::add);

    @Test
    void storesANewMatch() {
        applyMatchEvent.apply(STARTED);

        assertThat(matches.saved).containsExactly(Match.from(STARTED));
    }

    @Test
    void updatesAKnownMatch() {
        MatchEvent goal = event(
                MatchEventType.SCORE_CHANGED, KICKOFF.plusSeconds(60), live(ID, 1, 0, "2'"));

        applyMatchEvent.apply(STARTED);
        applyMatchEvent.apply(goal);

        assertThat(matches.saved).containsExactly(Match.from(STARTED), Match.from(goal));
        assertThat(evicted).containsExactly(ID, ID);
    }

    @Test
    void savesAndEvictsNothingForRepeatedAndOlderEvents() {
        applyMatchEvent.apply(STARTED);
        applyMatchEvent.apply(STARTED);
        applyMatchEvent.apply(event(
                MatchEventType.MATCH_SCHEDULED, KICKOFF.minusSeconds(60), scheduled(ID)));

        assertThat(matches.saved).containsExactly(Match.from(STARTED));
        assertThat(evicted).containsExactly(ID);
    }

    /** Remembers every save, so that a test can see which events were ignored. */
    private static class RecordingRepository implements MatchRepository {

        private final List<Match> saved = new ArrayList<>();

        @Override
        public Optional<Match> findForUpdate(String matchId) {
            return saved.stream()
                    .filter(match -> match.id().equals(matchId))
                    .reduce((first, second) -> second);
        }

        @Override
        public void save(Match match) {
            saved.add(match);
        }
    }
}
