# 8. Live gateway

Date: 2026-12-21, updated 2026-12-23 (live predictions) and 2027-01-01 (comments)

## Status

Accepted

## Context

Browsers should show a new score without asking for it again and again. The events are already on
`match-events`. Something must keep a connection open to every browser and pass the events on.

## Decision

### A separate service

The live gateway holds the WebSocket connections and nothing else. It has no database.

We rejected adding this to the match service. That service handles short requests and is limited by
its database, while the gateway is limited by the number of open connections. Apart, they can be
scaled and restarted on their own, and a restart of the match service disconnects nobody.

### STOMP with the broker inside Spring

Browsers connect to `/ws` and subscribe to `/topic/matches/live` or `/topic/matches/{matchId}`.
STOMP gives us subscriptions, so we do not invent our own protocol.

The gateway reads `prediction-events` with the same rules and forwards every event to
`/topic/predictions/live` and `/topic/predictions/{matchId}`. A `PredictionEvent` already carries only
what a browser shows, so it is sent unchanged, as `EventJson` writes it. The destinations are separate,
because a score and its prediction come from two topics and arrive at different times.

It also reads `comment-events` with the same rules and forwards every `CommentEvent` unchanged to
`/topic/comments/{matchId}`. There is no destination for the comments of all matches, because a page shows
only those of one. The event never has the text of a deleted comment (ADR 14).

Clients may only subscribe. The simple broker would forward a message from one browser to all
others, so `RejectClientMessages` refuses it and the connection is closed.

Spring sends messages with several threads, which can change their order. The publish order is
therefore preserved explicitly. Otherwise an old score could arrive after a new one.

### One consumer group per instance

Kafka gives each event to one member of a group. With a shared group, an instance would get only
some of the events, and its browsers would miss the others. The group id therefore ends with a
random UUID, so every instance receives everything.

A new group starts at the end of the topic (`latest`). Old events are not useful for live push.

We rejected a shared group with an external broker such as RabbitMQ behind all instances. It would
be one more system to run, and Kafka already does the distribution.

### No retries and no dead-letter topic

A message that fails is logged as a warning and skipped. A retry would delay the updates behind it,
and a late score is worth little. The next event of the match carries the full state again, so the
gap closes by itself. The match service reads the same topic and already keeps invalid events on
`match-events.DLT`, so a second copy would add nothing. A comment is not repeated by a later event, but it
is in the comment service, and the page loads it there.

## Consequences

- An update can be lost, for example while a browser reconnects or the gateway restarts. After
  each connect, the frontend must load the current state from the match service, the
  prediction service and the comment service.
- The comment service must create `comment-events` first, so the gateway starts after it. If a topic is
  missing at the start, Kafka clients look for it again only after 5 minutes.
- An event can arrive twice. This is harmless, because it carries the full state.
- `fixture-events` is not read, so a cancelled or rescheduled match is not pushed.
- Every start leaves an unused consumer group behind. Kafka removes it after its offsets expire,
  by default after 7 days.
- Every instance reads the whole topic. More instances help with more browsers, not with more
  events.
- The simple broker sends no heartbeats yet, so a broken connection can stay unnoticed for a while.
