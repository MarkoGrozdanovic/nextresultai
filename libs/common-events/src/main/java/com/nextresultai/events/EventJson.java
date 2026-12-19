package com.nextresultai.events;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converts events to JSON and back.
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
}
