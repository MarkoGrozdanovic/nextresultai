# 4. Ingestion and change detection

Date: 2026-12-19

## Status

Accepted

## Context

Data providers return the current state of matches when they are asked. They do not say what
changed. The other services need events, and only when something really changed. The ingestion
service can stop at any time, and Kafka, Redis or the provider can be unavailable.

Development and demos also need live matches at any hour, without a paid API.

## Decision

### Polling and comparing

The service polls the provider at a fixed interval and compares each match with its last known
state. `MatchChangeDetector` does the comparison. It is plain Java without Spring or I/O.

| Change | Event | Topic |
| --- | --- | --- |
| New fixture | `MATCH_SCHEDULED` | `fixture-events` |
| Kickoff moved, postponed or scheduled again | `MATCH_RESCHEDULED` | `fixture-events` |
| Cancelled before the start | `MATCH_CANCELLED` | `fixture-events` |
| In play now, or seen in play for the first time | `MATCH_STARTED` | `match-events` |
| Other score, also a lower one after a correction | `SCORE_CHANGED` | `match-events` |
| Halftime, second half, abandoned | `STATUS_CHANGED` | `match-events` |
| Finished | `MATCH_FINISHED` | `match-events` |
| Only the clock changed | `CLOCK_UPDATED` | `match-events` |

One poll can give several events for a match, for example a goal and halftime. `CLOCK_UPDATED` is
sent only if there is no other event, because every event carries the full snapshot.

### State in Redis

The last snapshot of each match is stored under `ingest:match:<matchId>` for 2 days. The set
`ingest:live-matches` holds the matches that were live at the last poll. When one of them is
missing from the live list, the service asks the provider for its final state. If there is no
answer, it tries again at the next poll and never invents a result.

We rejected keeping the state in memory, because every restart would publish all live matches as
new. We rejected a PostgreSQL database, because this state is small, short-lived and can be
rebuilt.

### Publish first, then save

The new state is saved only after Kafka has acknowledged the events. If publishing fails, the
next poll finds the same change again. Events are therefore delivered at least once. The
producer uses `acks=all` and is idempotent, which prevents duplicates only within its own
retries. A repeated change is a new event with a new `eventId`.

We rejected Kafka transactions, because they do not include Redis.

### One thread for all jobs

The live poll and the fixture sync share one scheduler thread, so they never change the same
match at the same time. The fixture sync skips matches that have started.

### Simulator without state

The simulator is the default provider. It calculates each match from a seed, the kickoff time,
which is also the match id, and the current time. After a restart the same matches continue
where they should be. With random state in memory, stored matches would disappear and ids could
be reused.

It plays thousands of matches per day, so it announces only those of the next 2 hours. For this
reason the fixture sync runs every hour by default. Once a day is enough for a real provider.

## Consequences

- Consumers get few, meaningful events and do not need to know the provider.
- Consumers must accept repeated changes. A repeated event has the same snapshot content or a
  newer one, so applying it again is safe.
- Changes between two polls are seen together. Two goals in one interval give one
  `SCORE_CHANGED`.
- A match that starts and ends while the service is down gets no `MATCH_FINISHED`, because it was
  never in the live set. A later step can compare the results of past days to close this gap.
- Only one instance of the service may run. A second one would publish every change again.
- A new seed, speed or kickoff interval changes matches that are already known. Reset the local
  data after changing them.
