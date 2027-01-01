package com.nextresultai.events;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converts match events, match snapshots, prediction events and comment events to JSON and back.
 *
 * <p>All services use this class, so the format does not depend on how a service configures its
 * own mapper. Dates are written as ISO-8601 text. Unknown properties are ignored, so a producer
 * can add a field before the consumers know it. Unknown enum values are rejected.
 */
public final class EventJson {

    // Both settings are defaults in Jackson 3. They are explicit because they are part of the
    // contract and must not change with a library upgrade.
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private EventJson() {
    }

    /** Writes the event as JSON. */
    public static String toJson(MatchEvent event) {
        Require.present(event, "event");
        return MAPPER.writeValueAsString(event);
    }

    /**
     * Reads an event from JSON.
     *
     * @throws IllegalArgumentException if {@code json} is {@code null} or contains no event
     * @throws JacksonException         if the JSON is malformed or the event is not valid
     */
    public static MatchEvent fromJson(String json) {
        Require.present(json, "json");
        MatchEvent event = MAPPER.readValue(json, MatchEvent.class);
        // The JSON literal null is read as a null reference.
        Require.present(event, "event");
        return event;
    }

    /**
     * Writes a single snapshot as JSON, in the same format as inside an event. Services use it to
     * store the last known state of a match.
     */
    public static String snapshotToJson(MatchSnapshot snapshot) {
        Require.present(snapshot, "snapshot");
        return MAPPER.writeValueAsString(snapshot);
    }

    /**
     * Reads a snapshot written by {@link #snapshotToJson}.
     *
     * @throws IllegalArgumentException if {@code json} is {@code null} or contains no snapshot
     * @throws JacksonException         if the JSON is malformed or the snapshot is not valid
     */
    public static MatchSnapshot snapshotFromJson(String json) {
        Require.present(json, "json");
        MatchSnapshot snapshot = MAPPER.readValue(json, MatchSnapshot.class);
        Require.present(snapshot, "snapshot");
        return snapshot;
    }

    /** Writes a prediction event as JSON. */
    public static String predictionToJson(PredictionEvent event) {
        Require.present(event, "event");
        return MAPPER.writeValueAsString(event);
    }

    /**
     * Reads a prediction event from JSON.
     *
     * @throws IllegalArgumentException if {@code json} is {@code null} or contains no event
     * @throws JacksonException         if the JSON is malformed or the event is not valid
     */
    public static PredictionEvent predictionFromJson(String json) {
        Require.present(json, "json");
        PredictionEvent event = MAPPER.readValue(json, PredictionEvent.class);
        Require.present(event, "event");
        return event;
    }

    /** Writes a comment event as JSON. */
    public static String commentToJson(CommentEvent event) {
        Require.present(event, "event");
        return MAPPER.writeValueAsString(event);
    }

    /**
     * Reads a comment event from JSON.
     *
     * @throws IllegalArgumentException if {@code json} is {@code null} or contains no event
     * @throws JacksonException         if the JSON is malformed or the event is not valid
     */
    public static CommentEvent commentFromJson(String json) {
        Require.present(json, "json");
        CommentEvent event = MAPPER.readValue(json, CommentEvent.class);
        Require.present(event, "event");
        return event;
    }
}
