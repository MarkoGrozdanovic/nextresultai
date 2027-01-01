# 9. Frontend

Date: 2026-12-21, updated 2026-12-22 (WebSocket updates with polling as fallback) and
2026-12-23 (predictions, then a new layout and visual design). ADR 15 adds the login and the comments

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

There is no UI, chart, router or data-fetching library. One page with a few requests and one line chart
does not need them.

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

The page loads the live matches and the matches of the selected day over REST, then connects to the
live gateway with `@stomp/stompjs` and subscribes to `/topic/matches/live`. The gateway has no replay,
so the page loads both lists again after every connect, the first one and each reconnect. Updates that
arrive later are applied to the loaded lists:

- A score, clock or status change is patched into the match with the same id, in both lists. The
  update carries the full state, so the page never needs an earlier one. The match keeps its React
  key, so the score flashes as it did with polling.
- A start or an end changes which matches are live and how they are grouped. The page does not
  guess this, it loads both lists again from the match service. The first event loads them at once,
  later ones at most once per 2 seconds, because a catch-up can send hundreds of starts and ends.
- An update of a match that is not on the page is ignored, for example one of the other sport. So
  are scheduled, rescheduled and cancelled matches: the update has no kickoff time, and the fixture
  sync sends many at once. They appear with the next load.

The client reconnects by itself. It waits 1 second after the first failure, doubles the wait after
each one, and stops at 30 seconds. While there is no connection, the page loads both lists every 30
seconds, counted from the last answer, so slow requests never overlap. While it is connected, it does
not poll. The top bar has a dot for the connection: a ring before the first connect, a filled blue dot
while connected, and a bright ring after the connection was lost. Its tooltip says the same in words.
If a load fails, the page keeps the old matches and says that they are older.

We rejected polling alone, which we built first: a score could be 30 seconds old. We rejected
patching starts and ends into the lists: the page would need the grouping and sorting rules of the
match service.

### Predictions

A live or upcoming row has a thin line with the chances of a home win, a draw and an away win. An
upcoming row also shows the chance of the favorite next to its name. The detail panel shows the chances
as whole percentages, the expected final score and the home team's chance over time.

- The percentages add up to 100 before they are written as text. A chance that is not zero but below 1%
  is written as "<1%", and one above 99% that is not certain as ">99%".
- A finished match shows the chances from its kickoff, because its last prediction is only the result.
- The panel loads the timeline again with every new prediction of its match. It is published before the
  prediction service commits it, so the page adds the pushed one if the answer does not have it yet.
- The chart has steps instead of slopes: a chance is valid until the next event.
- The predictions of the live matches are loaded with one request after every load of the lists. That
  includes every connect, every start of a match and the fallback polling.
- The favorites are loaded only for rows on the screen, found with an `IntersectionObserver`. Rows
  that appear within 100 ms share one request. The list of today can have hundreds of matches, and
  most visitors never scroll to all of them.
- Changes arrive on `/topic/predictions/live` and replace the prediction of their match. An answer of
  the REST API can arrive after a newer event, so the one with the later `occurredAt` wins. A
  pre-match prediction has none and is always the oldest.
- A failed request is only logged. The panel keeps its skeleton and the row stays without a line, and
  the next load or event fills them. The scores are the reason for the visit, so a missing extra must
  not look like an error.
- The expected score is rounded. In basketball the page takes the most likely score instead, which is
  the same number except that it is never a tie.

We rejected putting the predictions into the answer of the match service. It would have to call the
prediction service for every list, and a failure there would slow down or break the scores.

### Layout

A sidebar filters the list by live matches, sport or league, and the search by team, league and country.
Both work in the browser on the loaded day, so they answer at once and the counts are always complete.
Only the date strip loads other matches. The price is that a visitor who wants only one sport loads both.

Live matches are pinned above the leagues. A league shows the matches around the next kickoff, and
buttons show the earlier and later ones, because the simulator creates up to 2,880 matches per day. We
rejected a library for virtual scrolling: `content-visibility` lets the browser skip rows that are far
away.

A click opens the details in a panel, so the list keeps its place. Next to a wide list it is not modal.
On a phone it covers the page, which becomes `inert`. The same is true for the sidebar as a drawer.

### Visual design

The style is minimal: near-black surfaces, hairline borders and much space. One blue accent stands for
live play, selection and focus, and the only other colors are the small team dots. Glass with a blurred
background is used only for the sidebar and the panel. Text uses Inter with tabular numbers for scores
and times. It is self-hosted with `@fontsource`, so no request goes to a font CDN. There is only a dark
theme: all colors are CSS variables in `index.css`, and `theme.test.ts` checks their contrast. Teams get
a generated monogram (a code and a dot in a color from the team name) instead of a crest, because
crests are protected by trademark.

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
- The types in `src/api/predictions.ts` are written by hand and must follow `LatestPredictionResponse`
  and `LivePredictionResponse`.
- The score and its prediction arrive separately, so for a moment a row can show a new score with the
  old chances.
- The day has no pages in the API, so every load brings all its matches, up to 2,880 with simulated
  data.
- TypeScript stays on version 6.0 until `typescript-eslint` supports version 7.
