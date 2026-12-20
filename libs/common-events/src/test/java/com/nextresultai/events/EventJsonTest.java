package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;

class EventJsonTest {

    @Test
    void roundTripKeepsEvent() {
        MatchEvent event = TestEvents.scoreChanged();

        assertThat(EventJson.fromJson(EventJson.toJson(event))).isEqualTo(event);
    }

    @Test
    void roundTripKeepsMissingScoresAndClock() {
        MatchEvent event = MatchEvent.create(MatchEventType.MATCH_SCHEDULED,
                TestEvents.OCCURRED_AT, "sim", TestEvents.scheduledMatch());

        assertThat(EventJson.fromJson(EventJson.toJson(event))).isEqualTo(event);
    }

    @Test
    void writesDatesAsIso8601() {
        assertThat(EventJson.toJson(TestEvents.scoreChanged()))
                .contains("\"occurredAt\":\"2026-12-19T16:07:30Z\"")
                .contains("\"kickoff\":\"2026-12-19T15:00:00Z\"");
    }

    @Test
    void ignoresUnknownFieldsAtEveryLevel() {
        MatchEvent event = TestEvents.scoreChanged();
        // Adds a field at the start of every JSON object: event, match, league and both teams.
        String json = EventJson.toJson(event).replace("{", "{\"addedLater\":[1,2],");

        assertThat(EventJson.fromJson(json)).isEqualTo(event);
    }

    @Test
    void reportsMissingRequiredField() {
        String json = EventJson.toJson(TestEvents.scoreChanged())
                .replace("\"matchId\":\"api-football:1035045\",", "");

        assertThatExceptionOfType(JacksonException.class)
                .isThrownBy(() -> EventJson.fromJson(json))
                .withMessageContaining("matchId is required");
    }

    @Test
    void rejectsUnknownEnumValue() {
        String json = EventJson.toJson(TestEvents.scoreChanged())
                .replace("SCORE_CHANGED", "ADDED_LATER");

        assertThatExceptionOfType(JacksonException.class)
                .isThrownBy(() -> EventJson.fromJson(json))
                .withMessageContaining("ADDED_LATER");
    }

    @Test
    void rejectsNull() {
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.toJson(null))
                .withMessage("event is required");
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.fromJson(null))
                .withMessage("json is required");
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.fromJson("null"))
                .withMessage("event is required");
    }

    @Test
    void roundTripKeepsSnapshot() {
        MatchSnapshot live = TestEvents.liveMatch();
        MatchSnapshot scheduled = TestEvents.scheduledMatch();

        assertThat(EventJson.snapshotFromJson(EventJson.snapshotToJson(live))).isEqualTo(live);
        assertThat(EventJson.snapshotFromJson(EventJson.snapshotToJson(scheduled)))
                .isEqualTo(scheduled);
    }

    @Test
    void rejectsNullSnapshot() {
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.snapshotToJson(null))
                .withMessage("snapshot is required");
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.snapshotFromJson(null))
                .withMessage("json is required");
        assertThatIllegalArgumentException().isThrownBy(() -> EventJson.snapshotFromJson("null"))
                .withMessage("snapshot is required");
    }
}
