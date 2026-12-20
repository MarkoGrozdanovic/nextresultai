# 7. Match read cache

Date: 2026-12-20

## Status

Accepted

## Context

Many visitors read the same live matches again and again, and each read is a database query. A
cache must not show old results for long, and it must not hide that a match is stale (ADR 6).

## Decision

### Redis with a lifetime of 3 seconds

`CachedMatchQueries` sits between the controller and PostgreSQL.

| Read | Key | Removed |
| --- | --- | --- |
| One match | `match:one:<matchId>` | After an event changed the match, or after 3 seconds |
| Live matches | `match:live:<sport>` or `match:live:ALL` | After 3 seconds |
| Matches of a day | not cached | |

Reads never extend the lifetime. Empty results are not cached, so requests for unknown ids cannot
fill Redis.

We rejected removing the live lists after each event. With many live matches there are several
events per second, so the lists would almost never be read from the cache.

### The stored state is cached, not the response

`Match.isStale` is still checked at every read, with the current time. A cached match therefore
becomes `UNKNOWN` at the same moment as one from the database.

### Removed after the commit

A match is removed from the cache only after the transaction of the event has committed. Before
that, another request could read the old row and cache it again. A rollback removes nothing.

### Redis is optional

If Redis fails or needs more than 500 ms, the API reads from PostgreSQL. A failed removal is only
logged, because the match is already stored and the entry expires soon. Redis is not part of the
health status of the service.

## Consequences

- A request that reads the old row just before the commit can cache it just after the removal. The
  old state is then shown for up to 3 seconds.
- The live list can be up to 3 seconds behind a single match.
- While Redis does not answer, each cached read and each applied event takes up to 500 ms longer.
