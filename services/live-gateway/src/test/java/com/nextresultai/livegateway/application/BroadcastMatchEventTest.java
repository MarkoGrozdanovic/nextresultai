package com.nextresultai.livegateway.application;

import static com.nextresultai.livegateway.TestMatchEvents.OCCURRED_AT;
import static com.nextresultai.livegateway.TestMatchEvents.goal;
import static com.nextresultai.livegateway.TestMatchEvents.withoutScore;
import static org.assertj.core.api.Assertions.assertThat;

import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.PredictionEvent;
import com.nextresultai.events.Sport;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BroadcastMatchEventTest {

    private final List<LiveMatchUpdate> published = new ArrayList<>();
    private final BroadcastMatchEvent broadcastMatchEvent =
            new BroadcastMatchEvent(new LiveUpdatePublisher() {
                @Override
                public void publish(LiveMatchUpdate update) {
                    published.add(update);
                }

                @Override
                public void publish(PredictionEvent event) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public void publish(CommentEvent event) {
                    throw new UnsupportedOperationException();
                }
            });

    @Test
    void publishesTheStateOfTheMatch() {
        broadcastMatchEvent.broadcast(goal("sim:7", 2, 1));

        assertThat(published).containsExactly(new LiveMatchUpdate("sim:7",
                MatchEventType.SCORE_CHANGED, Sport.FOOTBALL, "Premier League",
                "Arsenal", "Chelsea", 2, 1, MatchStatus.LIVE, "67'", OCCURRED_AT));
    }

    @Test
    void keepsAMissingScoreAndClockEmpty() {
        broadcastMatchEvent.broadcast(withoutScore("sim:7"));

        assertThat(published).containsExactly(new LiveMatchUpdate("sim:7",
                MatchEventType.STATUS_CHANGED, Sport.FOOTBALL, "Premier League",
                "Arsenal", "Chelsea", null, null, MatchStatus.POSTPONED, null, OCCURRED_AT));
    }
}
