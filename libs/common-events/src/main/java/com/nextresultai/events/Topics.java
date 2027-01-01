package com.nextresultai.events;

/**
 * Names of the Kafka topics.
 *
 * <p>The record key is always the {@code matchId}. Kafka then keeps all events of one match in
 * the same partition, so consumers of a topic read them in the order they were sent.
 */
public final class Topics {

    /** Events of matches in progress, such as score, status and clock changes. */
    public static final String MATCH_EVENTS = "match-events";

    /** Changes to the fixture list, such as scheduled, rescheduled and cancelled matches. */
    public static final String FIXTURE_EVENTS = "fixture-events";

    /** Changes of the live predictions, as {@link PredictionEvent}. */
    public static final String PREDICTION_EVENTS = "prediction-events";

    /** New and deleted comments, as {@link CommentEvent}. */
    public static final String COMMENT_EVENTS = "comment-events";

    private Topics() {
    }

    /**
     * Returns the topic for events that a consumer of the given topic could not process, for
     * example {@code "match-events.DLT"}.
     */
    public static String deadLetter(String topic) {
        return topic + ".DLT";
    }
}
