# CLAUDE.md

## Project goal

NextResultAI is an English-language website with live and upcoming football and basketball
results, AI predictions of final scores, odds, and comments. It is an event-driven
microservices system and a portfolio project for Java software engineer applications, so code
quality and clean structure matter more than speed.

Odds are information only. Never add betting features or bookmaker links.

## Module layout

Existing:

- `libs/common-events`: shared Kafka event contracts. Plain jar, no Spring.
- `services/ingestion-service`: Spring Boot app, port 8081. Polls a data provider and publishes
  changes to Kafka. The default provider is a simulator.
- `services/match-service`: Spring Boot app, port 8082. Reads the match events from Kafka and
  stores the matches in PostgreSQL. Offers them over a read-only REST API with a Redis cache.
- `services/live-gateway`: Spring Boot app, port 8083. Pushes the live match events, the live
  predictions and the comments from Kafka to browsers over WebSocket (STOMP). Has no database.
- `services/prediction-service`: Spring Boot app, port 8084. Reads the match events from Kafka,
  rates every team with Elo and stores one pre-match prediction per match in PostgreSQL. Updates it
  live during the match and publishes the changes to Kafka. Offers all over a read-only REST API.
- `services/comment-service`: Spring Boot app, port 8085. Stores the comments of users on matches in
  PostgreSQL and publishes them to Kafka. Reading is public, writing needs a token of Keycloak.
- `frontend`: React app with TypeScript and Vite, dev server on port 5173. Shows the matches from
  match-service with the predictions from prediction-service and the comments from comment-service, and
  applies the live updates from live-gateway. Login with Keycloak. Not part of the Maven build.
- `docker-compose.yml`, `.env.example`: local infrastructure for development, and the whole application
  in the profile `app`.
- `services/*/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`: the container images.
- `infra/postgres/init`: script that creates one database and user per service.
- `infra/keycloak`: the realm that Keycloak imports at its first start.
- `scripts/dev.sh`: starts and stops the whole local setup, as processes or in Docker.
- `.github/workflows/ci.yml`: tests everything, and publishes the images on `main`.
- `.github/dependabot.yml`: weekly dependency updates.
- `docs/adr`: architecture decision records.

Planned, created only when a step asks for them:

- `libs/common-web`
- `services/`: `odds-service`, `ai-insight-service`, `notification-service`,
  `user-service`, `api-gateway`
- `deploy/`

The root `pom.xml` inherits from `spring-boot-starter-parent` and manages internal module
versions. Only runnable services declare `spring-boot-maven-plugin`.

## Conventions

- Use Java 21 features where they make the code clearer.
- Use records for DTOs and events.
- Use constructor injection only, no field injection.
- No Lombok.
- Use a hexagonal layout inside each service, under its base package:
  - `domain`: business model and rules, no framework code
  - `application`: use cases and ports
  - `adapter`: web, Kafka, database and external API code
- Write tests for every class with logic.
- Use Conventional Commits, for example `feat(ingestion): add fixture polling`.
- Never run git commands (init, add, commit, push, branch). The user handles all version control.
- Add a dependency only in the step that needs it. Use the Spring Boot 4 starter names, for
  example `spring-boot-starter-webmvc`, not `spring-boot-starter-web`.
- Record significant architecture decisions as a new file in `docs/adr`.

## Event conventions

- All Kafka events live in `libs/common-events`, package `com.nextresultai.events`. This module
  never depends on Spring. See `docs/adr/0003-event-contracts.md`.
- Every message is a `MatchEvent` that carries a full `MatchSnapshot`, never only the changes.
  Create new events with `MatchEvent.create(...)`. The only exceptions are `prediction-events`,
  which carries a `PredictionEvent`, and `comment-events`, which carries a `CommentEvent`.
- Use the topic names from `Topics`. The record key is always the `matchId`.
- `matchId` is prefixed with the provider, for example `api-football:1035045` or `sim:7`.
- `homeScore` and `awayScore` are both set or both null. Null means "no score yet", not 0.
- Read and write the JSON of match events, match snapshots, prediction events and comment events only
  with `EventJson`, never with another mapper.
- Adding an optional field is compatible. Removing, renaming or retyping a field, or adding a
  required one, is breaking: increase the `CURRENT_VERSION` of that event and write an ADR.
- A new enum value breaks old consumers. Update all consumers before a producer sends it.
- If `MatchEventContractTest`, `PredictionEventContractTest` or `CommentEventContractTest` fails, the
  JSON format changed. Do not edit the files in `src/test/resources/contracts` just to make it pass.
  Decide first if the change is compatible.

## Ingestion rules

See `docs/adr/0004-ingestion-change-detection.md`.

- A new data provider implements `SportsDataProvider` in its own `adapter` package and is
  selected with `nextresultai.provider`.
- `MatchChangeDetector` alone decides which events are sent. Keep it free of Spring and I/O.
- Publish first, then save the state in Redis. Events are delivered at least once.
- Redis keys start with `ingest:`: `ingest:match:<matchId>` (2 days), `ingest:live-matches` and
  `ingest:caught-up-until` (never expires).
- The catch-up continues where the last one ended, minus its window. Never let it look back only from
  now, or an outage longer than the window leaves matches without a result.
- The service that publishes to a topic creates it with a `NewTopic` bean.
- All jobs run on one scheduler thread, and only one instance of the service may run.
- The simulator keeps no state: a match depends only on seed, kickoff time and current time.

## Match service rules

See `docs/adr/0005-match-service-event-consumption.md`.

- `Match` alone decides whether an event is applied: only if its `occurredAt` is newer than the
  last applied one. There is no table of processed event ids.
- One event is one transaction. The offset is committed after it, so never turn on auto-commit.
- `TransientFailures` alone decides how a failed event is handled. Transient: retried without
  limit. Permanent (everything else): 3 retries, then the dead-letter topic `<topic>.DLT`.
- `CachedMatchQueries` caches stored matches in Redis, never API responses, so `isStale` is checked
  at every read. Keys start with `match:` and expire after 3 seconds. Evict only after the commit.
- The service must work without Redis: cache errors are logged, never thrown. See
  `docs/adr/0007-match-read-cache.md`.
- League and team ids in the database start with the provider, for example `api-football:39`.
- `Match.isStale` alone decides if a stored status is too old to be true. The API shows such a
  match as `UNKNOWN` and leaves it out of the live list. See `docs/adr/0006-match-read-api.md`.
- Controllers read through `MatchQueries` and return response records. Errors are problem details.
- Change the schema only with a new Flyway migration. Never edit one that was already applied.

## Prediction service rules

See `docs/adr/0010-prediction-model.md`.

- The domain models (`EloRatings`, `FootballModel`, `BasketballModel`) are pure Java: no Spring, no
  I/O, no state.
- Every constant of the model is in `ModelParameters`. Change `MODEL_VERSION` only when the pre-match
  model changes. Values that only the live model uses do not need a new version.
- The first event of a match creates its pre-match prediction. Later events never change it.
- `LiveForecast` computes the live prediction from the pre-match one, the score and the clock.
  `GameClock` alone reads clocks. An unknown clock gives no live prediction, never an error.
- `PredictionSnapshot.isWorthStoringAfter` alone decides what goes into `prediction_snapshots`: only
  newer events, and the clock alone only after a change of 2 percentage points.
- Every stored snapshot is published to `prediction-events` before the commit, so events can repeat.
- `rating_updates` alone makes the rating update idempotent: one row per finished match, keyed by
  its id. Lock both team ratings in the order of their ids.
- Reliability is the same as in the match service: one transaction per event, offset after it,
  `TransientFailures` decides retries and dead letters. Keep both copies of `TransientFailures` the
  same until they move to a shared library.
- Team and league ids start with the provider, as in the match service.

## Comment service rules

See `docs/adr/0014-comment-service.md`.

- `SecurityConfiguration` alone decides which role may call which path, and refuses every other path.
  `Comment.canBeDeletedBy` alone decides who may delete a comment.
- The author comes only from the token: `sub` is the identity, `preferred_username` only a name to show.
- `NewComment` alone checks the text. It is stored as plain text and never escaped. Whoever shows it must
  treat it as text, never as HTML.
- Deleting is soft. Never send the text of a deleted comment, in the API or in an event.
- The id of a comment is also the order and the cursor of the list.
- The event is published before the commit, so events can repeat or belong to a change that was rolled back.
- The rate limit is one script in Redis with a sliding window. If Redis fails, the comment is allowed and a
  warning is logged. Keys start with `comment:`.
- All errors are problem details from `CommentExceptionHandler`, also those of the security filters.
- Tests never use a real Keycloak: `jwt()` in controller tests, `TestIdentityProvider` in the integration
  test, which also checks `iss` and `aud`.

## Live gateway rules

See `docs/adr/0008-live-gateway.md`.

- Every instance has its own consumer group and reads only new events of `match-events`,
  `prediction-events` and `comment-events`. It starts after the services that create these topics.
- Live push is best effort: a failed message is logged and skipped. No retries, no dead letters.
- Browsers may subscribe but never send. `RejectClientMessages` enforces this.
- Keep `setPreservePublishOrder(true)`, or an old score can arrive after a new one.
- `LiveMatchUpdate`, `PredictionEvent` and `CommentEvent` are the JSON contracts with the frontend. The
  two events are forwarded unchanged, a `CommentEvent` only to `/topic/comments/{matchId}`.

## Frontend rules

See `docs/adr/0009-frontend.md`.

- Call the backend only through `src/api`, with relative URLs. The Vite proxy forwards
  `/api/predictions` to prediction-service, `/api/comments` to comment-service and the rest of `/api` to
  match-service, in this order. So never add CORS settings to a service for the frontend.
- The types in `src/api/matches.ts` must equal the JSON of `MatchResponse` and `LiveLeagueResponse`,
  those in `src/api/predictions.ts` the JSON of `LatestPredictionResponse` and
  `LivePredictionResponse`, those in `src/api/comments.ts` the JSON of `CommentPageResponse`, and those in
  `src/api/live.ts` the JSON of `LiveMatchUpdate`, `PredictionEvent` and `CommentEvent`. Change both
  sides in the same step.
- Live updates come over STOMP from `/ws`, which the Vite proxy forwards to live-gateway.
  `reactionTo` alone decides what an update does: patch the match, load both lists again, or
  nothing. Load both lists after every connect, because the gateway has no replay. Starts and ends load
  them at most once per 2 seconds, and the last one is never lost.
- Predictions are an extra: a failed load shows a skeleton or nothing, never an error. Load those of
  the live matches after every load of the lists, and those of upcoming matches only when their row
  is on the screen. `mergePredictions` alone decides which prediction is newer.
- `src/auth.ts` alone knows `oidc-client-ts` and the tokens. Tokens stay in memory, never in `localStorage`
  or `sessionStorage`. Send a request with a token only through `withToken`, which renews it once after a
  401. Public reads send no token.
- An unfinished comment must survive the end of a login and the way to the login page (`Draft`).
- Comment text is shown only as text. Never use `dangerouslySetInnerHTML`.
- `comments.ts` alone merges comments from pages, events and own requests. Load the newest page again after
  every reconnect.
- A component that handles Escape itself calls `preventDefault`, or the page closes the detail panel.
- Poll every 30 seconds only while the WebSocket is disconnected.
- The port 5173 is fixed, because the live gateway accepts only this origin.
- A null score means "no score yet": show the kickoff, not 0. Show times in the browser's time zone.
- TypeScript strict mode, no `any`. Function components only, one global CSS file, no UI library.
- Test with Vitest and React Testing Library, next to the source file. Check what the user sees. Replace
  `oidc-client-ts` with `testOidcClient.ts` and `@stomp/stompjs` with `testStompClient.ts`.
- Keep TypeScript on 6.0 until `typescript-eslint` supports version 7.
- `listing` alone decides which matches the list shows. The sidebar and the search filter the loaded day
  in the browser. Only the date strip loads other matches.
- `outcomePercents` alone turns chances into text. Never show 0% or 100% for something that can still
  change: it is "<1%" or ">99%".
- Every color is a CSS variable in `index.css`. The blue accent is only for live play, selection, focus
  and the home team's chance. Team dots are the only other color. Glass (backdrop blur) is only for the
  sidebar and the detail panel.
- Self-host fonts with `@fontsource`, never a font CDN. Show generated monograms, never real crests.
- Touch targets have at least 44 px. Only `pointer: fine` may make them smaller. After layout changes,
  run `npm run check:overflow` with the dev server running.

## Commands

```bash
./mvnw clean verify                                      # build and test everything, needs Docker
./mvnw test                                              # tests only
./mvnw -pl services/ingestion-service -am verify         # one module and what it depends on
./mvnw install -DskipTests                               # before spring-boot:run, after changes in libs
./mvnw -pl services/ingestion-service spring-boot:run    # run a service
```

In `frontend/`:

```bash
npm install      # once, and after changes in package.json
npm run dev      # needs match-service (8082), live-gateway (8083), prediction-service (8084) and comment-service (8085)
npm test
npm run lint
npm run build    # checks the types too
```

## Dev script

```bash
./scripts/dev.sh start           # infrastructure, build, all services and the frontend
./scripts/dev.sh status          # what is running, and the URLs
./scripts/dev.sh logs <name>     # follow one log
./scripts/dev.sh restart <name>  # build and restart one service
./scripts/dev.sh stop            # stop the services, keep Docker running
./scripts/dev.sh stop --all      # also stop the containers, keep the data
./scripts/dev.sh docker up       # build the images and run everything in Docker
./scripts/dev.sh docker down     # remove the service containers; --all also the infrastructure
./scripts/dev.sh docker logs     # follow all logs, or those of one service
```

- Logs, PID files and the running jars are in `.dev/`, which is not in version control.
- The services run from copies of their jars, so a build never breaks a running service.
- Add every new service to `SERVICES` and `PORTS` in the script, in start order.
- The script must stop only processes that it started itself.
- The application runs as processes or in Docker, never both, because only one ingestion service may
  run. The script checks this before every start.

## Identity rules

See `docs/adr/0013-identity-provider.md` and `docs/adr/0015-login-and-comments-in-the-website.md`. The
frontend logs users in with Keycloak, and comment-service checks the tokens.

- `infra/keycloak/nextresultai-realm.json` is the source of the realm. Never change the realm only in the
  admin console. The import skips an existing realm: delete it there to import again, but ask the user
  first, because this deletes the registered users.
- The issuer is always `http://localhost:18081/realms/nextresultai`, also inside Docker. Only the
  `jwk-set-uri` of a service differs there: it uses `keycloak:8080`. Never accept a second issuer.
- A service must check `iss` and `aud` (`nextresultai-api`). The roles `user` and `admin` are in
  `realm_access.roles`.
- The frontend is a public client with Authorization Code and PKCE (S256). Never turn on the direct grant
  or the implicit flow in the realm file, and never add a client secret to the frontend.
- Every refresh token works once (`revokeRefreshToken`). If one is sent twice, Keycloak refuses all tokens of
  the website for that login. So `renewToken` in `auth.ts` alone renews tokens: one request at a time, one
  retry with the hidden frame, then the user must sign in again. Never turn on `automaticSilentRenew`.
- The client has no full scope. A new realm role reaches the token only with an entry in `scopeMappings`.
- The frontend gets the realm address and the client id from `VITE_KEYCLOAK_URL` and
  `VITE_KEYCLOAK_CLIENT_ID`. In Docker they are build arguments, so a change needs a new image.
- The test users `marko` and `fan` and their passwords are only for local development.

## Container rules

See `docs/adr/0011-containers.md`.

- The build context of every image is the project root. `.dockerignore` keeps `.env` and build output out.
- The Dockerfiles of the Java services differ only in name and port. Change all of them together.
- Pin the exact version of every base image. Containers never run as root.
- `application.yml` has the values for local development. `docker-compose.yml` replaces them with
  environment variables. Never add a Docker profile to a service.
- Every container of the application has the profile `app`, a health check, a port on `127.0.0.1` only,
  and `depends_on` with `service_healthy`. A consumer also waits for the service that creates its topics.
- `frontend/nginx.conf` replaces the Vite proxy. Change the routes in both files together.
- The images are built without tests, because the tests need Docker. Run `./mvnw verify` first.

## CI/CD rules

See `docs/adr/0012-ci-cd.md`.

- `ci.yml` runs the same commands as local development. Never add a check that works only in CI.
- Only a push to `main` publishes images. Every job has the least permissions that it needs.
- Add every new service to the matrix of the `docker` job. Tell the user to add the new check to the branch
  rule on GitHub. The job names are the names of the required checks, so do not rename them without need.
- The Java version in `ci.yml` must equal `java.version` in `pom.xml`. CI reads the Node.js
  major version from `frontend/.nvmrc`. Change it together with `frontend/Dockerfile` and `engines` in
  `package.json`.
- Name actions by major version. Use only actions of GitHub and Docker.
- Validate a changed workflow with `actionlint`.

## Local infrastructure

```bash
cp .env.example .env         # once, before the first start
docker compose up -d --wait  # start and wait until everything is healthy
docker compose ps            # status
docker compose down          # stop, keep data
docker compose --profile app up -d --build  # the whole application, on http://localhost:8080
docker compose --profile app down           # stop all of it, keep data
docker compose down -v       # stop and delete all data, ask the user first
```

| Tool | Host | Inside the Compose network |
| --- | --- | --- |
| Kafka | `localhost:19092` | `kafka:9092` |
| Kafka UI | `localhost:18080` | `kafka-ui:8080` |
| PostgreSQL | `localhost:15432` | `postgres:5432` |
| Redis | `localhost:16379` | `redis:6379` |
| Keycloak | `localhost:18081` | `keycloak:8080` |

- Host ports are the defaults plus 10000. Keep this rule for new tools. Keycloak is the exception, because
  Kafka UI already has 18080.
- Kafka does not create topics automatically. Services must create them explicitly.
- Each service uses only its own database, for example `match_db` with `match_user`.
- The PostgreSQL init script runs only when the data volume is empty.
- Add every new variable to `.env.example`.
