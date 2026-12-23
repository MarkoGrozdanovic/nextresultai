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

### Transient failures wait, permanent ones become dead letters

| Failure | Recognized by | Handling |
| --- | --- | --- |
| Transient | No database connection or a lost one, timeouts, locks and deadlocks, the SQL states `08*`, `40*`, `53*` and `57P*`, and a broker that is down while the prediction service publishes (ADR 10) | Retried without limit, with pauses of up to 10 seconds |
| Permanent | Everything else: unreadable JSON, invalid values, data that PostgreSQL rejects, bugs | 3 retries in about 4 seconds, then sent to the dead-letter topic |

`TransientFailures` alone makes this decision, and it checks all causes of an exception. While an
event is retried, its partition waits, so an outage skips nothing.

An unknown failure counts as permanent. Otherwise a bug would block a partition forever. With a
dead letter, the other matches continue and the event is not lost.

The topics are `match-events.DLT` and `fixture-events.DLT`. A dead letter keeps its key, value and
headers. Extra headers name the original topic, partition and offset, the consumer group and the
error. They are kept for 30 days. The offset is committed only after the dead letter is published.

The service creates both topics at startup and does not start without Kafka.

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
- A dead letter delays its partition by about 4 seconds. If a bug makes every event fail, the
  service becomes slow, but it loses nothing.
- Nothing reads the dead-letter topics yet. They must be checked by hand, for example in Kafka UI.
- Sending a dead letter to its topic again is safe. If a newer event was applied, it is ignored.
- A transient failure that is not in the list would put events on the dead-letter topic during an
  outage. It must then be added to `TransientFailures`.
