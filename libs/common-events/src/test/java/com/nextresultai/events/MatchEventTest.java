package com.nextresultai.events;

import static com.nextresultai.events.TestEvents.EVENT_ID;
import static com.nextresultai.events.TestEvents.OCCURRED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MatchEventTest {

    private static final MatchEventType TYPE = MatchEventType.SCORE_CHANGED;
    private static final MatchSnapshot MATCH = TestEvents.liveMatch();

    @Test
    void createFillsIdAndVersion() {
        MatchEvent first = MatchEvent.create(TYPE, OCCURRED_AT, "sim", MATCH);
        MatchEvent second = MatchEvent.create(TYPE, OCCURRED_AT, "sim", MATCH);

        assertThat(first).isEqualTo(new MatchEvent(
                first.eventId(), TYPE, MatchEvent.CURRENT_VERSION, OCCURRED_AT, "sim", MATCH));
        assertThat(first.eventId()).isNotEqualTo(second.eventId());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void requiresField(String field, ThrowingCallable creation) {
        assertThatIllegalArgumentException()
                .isThrownBy(creation)
                .withMessage(field + " is required");
    }

    static Stream<Arguments> requiresField() {
        return Stream.of(
                missing("eventId", () -> new MatchEvent(
                        null, TYPE, 1, OCCURRED_AT, "sim", MATCH)),
                missing("type", () -> new MatchEvent(
                        EVENT_ID, null, 1, OCCURRED_AT, "sim", MATCH)),
                missing("occurredAt", () -> new MatchEvent(
                        EVENT_ID, TYPE, 1, null, "sim", MATCH)),
                missing("source", () -> new MatchEvent(
                        EVENT_ID, TYPE, 1, OCCURRED_AT, null, MATCH)),
                missing("match", () -> new MatchEvent(
                        EVENT_ID, TYPE, 1, OCCURRED_AT, "sim", null)));
    }

    private static Arguments missing(String field, ThrowingCallable creation) {
        return arguments(field, creation);
    }

    @Test
    void rejectsVersionBelowOne() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MatchEvent(EVENT_ID, TYPE, 0, OCCURRED_AT, "sim", MATCH))
                .withMessage("version must be at least 1, but was 0");
    }
}
