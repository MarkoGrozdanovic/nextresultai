# 9. Frontend

Date: 2026-12-21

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

The Vite dev server forwards `/api` to the match service on port 8082. The browser sees only one
origin, so the match service needs no CORS settings. The code uses relative URLs, which stay the
same when the planned API gateway delivers everything from one address.

### Polling before WebSocket

The page loads its data over REST every 30 seconds. The REST request is needed in any case: the
gateway has no replay, so the current state must be loaded first and after each reconnect. We build
and test this part first, and add the WebSocket updates in the next step.

The next request starts 30 seconds after the last answer, so slow requests never overlap. If a
refresh fails, the page keeps the old matches and says that they are older.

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

- A score can be about 30 seconds old until the WebSocket updates are added.
- The TypeScript types in `src/api/matches.ts` are written by hand. A change of `MatchResponse` or
  `LiveLeagueResponse` must be repeated there, and no test finds a difference.
- The proxy exists only in development. A deployment must send `/api` to the match service itself.
- The list of today has no pages. The simulator creates up to 2,880 matches per day, so the page
  gets very long with simulated data.
- TypeScript stays on version 6.0 until `typescript-eslint` supports version 7.
