# 9. Frontend

Date: 2026-12-21, updated 2026-12-22 (WebSocket updates with polling as fallback) and
2026-12-23 (predictions)

## Status

Accepted

## Context

The match service offers live matches and the matches of a day over REST (ADR 6), and the live
gateway pushes updates over WebSocket (ADR 8). Visitors need a website that shows them.

## Decision

### React and TypeScript, built with Vite

The website is a single-page app in `frontend/`. The page changes while it is open, and React
updates only the parts that changed. TypeScript in strict mode finds missing cases, for example a
match without a score or a status that is not handled.

Vite gives a fast dev server and builds plain static files, which any web server can deliver.

We rejected Next.js. Server-side rendering helps search engines, but it needs one more server to
run, and the data is old after a few seconds. We rejected pages rendered by Spring, because live
updates would need much hand-written JavaScript.

There is no UI library, router or data-fetching library. One page with two requests does not need
them.

The frontend is not part of the Maven build. The Java modules can be built without Node.js, and
the frontend without a JDK.

### A dev proxy instead of CORS

The Vite dev server forwards `/api/predictions` to the prediction service on port 8084, the rest of
`/api` to the match service on port 8082, and `/ws` with WebSocket upgrade to the live gateway on
port 8083. The first matching rule wins, so the order matters. The browser sees only one origin, so
the services need no CORS settings, and the gateway sees the origin it allows. The code uses
relative URLs, which stay the same when the planned API gateway delivers everything from one
address.

### WebSocket updates, with polling as fallback

The page loads both lists over REST, then connects to the live gateway with `@stomp/stompjs` and
subscribes to `/topic/matches/live`. The gateway has no replay, so the page loads both lists again
after every connect, the first one and each reconnect. Updates that arrive later are applied to the
loaded lists:

- A score, clock or status change is patched into the match with the same id, in both lists. The
  update carries the full state, so the page never needs an earlier one. The match keeps its React
  key, so the score flashes as it did with polling.
- A start or an end changes which matches are live and how they are grouped. The page does not
  guess this, it loads both lists again from the match service.
- An update of a match that is not on the page is ignored, for example one of the other sport. So
  are scheduled, rescheduled and cancelled matches: the update has no kickoff time, and the fixture
  sync sends many at once. They appear with the next load.

The client reconnects by itself. It waits 1 second after the first failure, doubles the wait after
each one, and stops at 30 seconds. While there is no connection, the page loads both lists every 30
seconds, counted from the last answer, so slow requests never overlap. While it is connected, it
does not poll. The header shows "Connecting…" in grey until the first connect, then "Connected" in
green or "Reconnecting…" in amber, so a visitor knows if the scores may be old. If a load fails, the
page keeps the old matches and says that they are older.

We rejected polling alone, which we built first: a score could be 30 seconds old. We rejected
patching starts and ends into the lists: the page would need the grouping and sorting rules of the
match service.

### Predictions

A live card shows the chances as a bar in the monogram colors, in whole percentages that always add up
to 100, and the expected final score. An upcoming match shows its favorite at the end of its row.

- The predictions of the live matches are loaded with one request after every load of the lists. That
  includes every connect, every start of a match and the fallback polling.
- The favorites are loaded only for rows on the screen, found with an `IntersectionObserver`. Rows
  that appear within 100 ms share one request. The list of today can have hundreds of matches, and
  most visitors never scroll to all of them.
- Changes arrive on `/topic/predictions/live` and replace the prediction of their match. An answer of
  the REST API can arrive after a newer event, so the one with the later `occurredAt` wins. A
  pre-match prediction has none and is always the oldest.
- A failed request is only logged. The card keeps its skeleton and the row stays without a hint, and
  the next load or event fills them. The scores are the reason for the visit, so a missing extra must
  not look like an error.
- The expected score is rounded. In basketball the page takes the most likely score instead, which is
  the same number except that it is never a tie.

We rejected putting the predictions into the answer of the match service. It would have to call the
prediction service for every list, and a failure there would slow down or break the scores.

### Visual design

The theme is a floodlit stadium at night. Scores and clocks use Barlow Condensed with tabular
numbers, text uses Inter. Both are self-hosted with `@fontsource`, so no request goes to a font CDN.
There are two accents: green for the brand and live play, amber for basketball and halftime. There
is only a dark theme: all colors are CSS variables in `index.css`, and `color-scheme: dark` makes
the browser's controls and scrollbars dark too. Rows adapt to the width of their league card with
container queries, not to the window, so the same row works in one column or in two. Teams get a
generated monogram (initials on a color from the team name) instead of a crest, because crests are
protected by trademark.

## Consequences

- While connected, a score is as old as the path from Kafka to the browser. Without a connection,
  it can be about 30 seconds old.
- A load that answers after an update can bring back a slightly older state, because the match
  service and the gateway read Kafka independently. The next update of the match corrects it.
- The type in `src/api/live.ts` is written by hand too and must follow `LiveMatchUpdate`.
- The TypeScript types in `src/api/matches.ts` are written by hand. A change of `MatchResponse` or
  `LiveLeagueResponse` must be repeated there, and no test finds a difference.
- The proxy exists only in development. A deployment must send `/api/predictions` to the prediction
  service, the rest of `/api` to the match service, and `/ws` to the live gateway.
- The types in `src/api/predictions.ts` are written by hand and must follow `LatestPredictionResponse`.
- The score and its prediction arrive separately, so for a moment a card can show a new score with the
  old chances.
- The list of today has no pages. The simulator creates up to 2,880 matches per day, so the page
  gets very long with simulated data.
- TypeScript stays on version 6.0 until `typescript-eslint` supports version 7.
