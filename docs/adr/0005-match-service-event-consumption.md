# 5. Match service event consumption

Date: 2026-12-20

## Status

Accepted

## Context

The match service keeps the current state of every match in PostgreSQL. It learns about matches
only from `match-events` and `fixture-events`. Events are delivered at least once, and there is no
order between the two topics (ADR 3 and 4). The service can stop at any time, and the database can
be unavailable.

## Decision

### Only newer events are applied

Each match stores the `occurredAt` of the last applied event. An event is applied only if its own
`occurredAt` is later. Because every event carries the full snapshot, applying it replaces the
whole state, and skipping an older one loses nothing.

| Case | Result |
| --- | --- |
| The same event is delivered twice | Same time, ignored |
| An old fixture event arrives after the kickoff | Older, ignored |
| Several events from one poll | Same time and same snapshot, so the first one is enough |
| Ingestion repeats a change after a failure | Later time, applied again without harm |

Times are compared in microseconds, which is the precision of PostgreSQL.

We rejected a table of processed `eventId`s. It does not detect older events, it grows with every
event, and a repeated change from the ingestion service has a new id anyway. Using both checks
would add cost without covering another case.

### Database first, then the offset

Each event has its own transaction. The offset is committed after the transaction has succeeded.
If the service stops between the two, the event is delivered again and then ignored.

A failed event is retried without limit, with pauses of up to 10 seconds. The default of Spring
Kafka would skip it after a few attempts, for example during a restart of the database. An event
that cannot be read is logged and skipped, because it would fail forever. A later step will send
these events to a dead-letter topic.

### Provider prefix for leagues and teams

Events carry league and team ids without the provider. Two providers can use the same number for
different teams, so the tables store them with the prefix of the `matchId`, for example
`api-football:39`.

## Consequences

- Reading a topic again from the start is safe.
- Only the current state is stored. A history of goals would need its own table, and then also a
  check of the `eventId`.
- The order depends on the clock of the producer. If it jumps back, events are ignored until it
  has caught up. With one ingestion instance this is rare.
- An event that can be read but never stored blocks its partition until somebody fixes the cause.
  This is visible in the log, and no data is lost.
- Until there is a dead-letter topic, the log is the only trace of an unreadable event.
