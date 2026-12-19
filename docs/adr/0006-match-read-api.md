# 6. Match read API

Date: 2026-12-20

## Status

Accepted

## Context

The website needs live matches, the matches of a day and single matches. The match service has
this data in PostgreSQL, but a stored status can be wrong: if the ingestion service is down while
a match starts or ends, the event is never sent (ADR 4). Such a match would be shown as upcoming or
as live forever.

## Decision

### Stale matches are shown as UNKNOWN

`Match.isStale` compares the kickoff with the current time:

| Stored status | Stale when the kickoff is more than | Reason |
| --- | --- | --- |
| `SCHEDULED` | 3 hours ago | It should have started, even with a long delay |
| `LIVE`, `HALFTIME` | 4 hours ago | It should have ended, even with overtime and a long break |
| `FINISHED`, `POSTPONED`, `CANCELLED` | never | No start or end is expected |

The API shows a stale match with the status `UNKNOWN`. It keeps its last known score, but not its
clock. The list of live matches leaves it out, because it is not known to be in play.

The status is calculated at every read and never stored, so a late event still corrects the match.
`UNKNOWN` exists only in the API. A new value in the shared `MatchStatus` would break consumers
(ADR 3).

We rejected hiding stale matches everywhere, because a match would disappear without a reason. We
rejected an extra `stale` flag, because a client that ignores it would show the wrong status.

### A query port without locks

Controllers read through the port `MatchQueries`. `MatchRepository` stays for writing, where each
read locks the row. Entities never leave the persistence adapter.

### A day depends on the time zone

A day goes from its midnight to the next one in the requested time zone, so it has 23 or 25 hours
when the clocks change. The default is UTC.

### Problem details and OpenAPI

Errors are RFC 9457 problem details, which Spring creates. springdoc generates the OpenAPI
document and Swagger UI from the code. Version 3.3 is built for Spring Boot 4.2.

## Consequences

- After a longer outage, a match shows `SCHEDULED` or `LIVE` wrongly for some hours until it passes
  the limit.
- A match that is suspended for hours and then continues is shown as `UNKNOWN` until it has
  finished.
- The simulator plays a match in a few minutes, so the limits are very long for its matches.
- The list of a day has no pages. The simulator creates up to 2,880 matches per day, a real
  provider far fewer.
