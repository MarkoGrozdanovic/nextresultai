package com.nextresultai.events;

import java.time.Instant;
import java.util.UUID;

/**
 * The envelope of every match message on Kafka.
 *
 * <p>It always carries the full state of the match, so a consumer never needs earlier events to
 * understand this one.
 *
 * @param eventId    unique id of the event, which consumers can use to skip duplicates, required
 * @param type       what happened, required
 * @param version    version of the JSON format, at least 1
 * @param occurredAt when it happened, required
 * @param source     what produced the event, for example {@code "api-football"}, required
 * @param match      state of the match after the event, required
 */
public record MatchEvent(
        UUID eventId,
        MatchEventType type,
        int version,
        Instant occurredAt,
        String source,
        MatchSnapshot match) {

    /** The format version of newly created events. Increase it only for breaking changes. */
    public static final int CURRENT_VERSION = 1;

    public MatchEvent {
        Require.present(eventId, "eventId");
        Require.present(type, "type");
        if (version < 1) {
            throw new IllegalArgumentException("version must be at least 1, but was " + version);
        }
        Require.present(occurredAt, "occurredAt");
        Require.notBlank(source, "source");
        Require.present(match, "match");
    }

    /** Creates a new event with a random id and the {@link #CURRENT_VERSION}. */
    public static MatchEvent create(
            MatchEventType type, Instant occurredAt, String source, MatchSnapshot match) {
        return new MatchEvent(UUID.randomUUID(), type, CURRENT_VERSION, occurredAt, source, match);
    }
}
