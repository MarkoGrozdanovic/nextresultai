# NextResultAI

[![CI](https://github.com/MarkoGrozdanovic/nextresultai/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MarkoGrozdanovic/nextresultai/actions/workflows/ci.yml?query=branch%3Amain)

> **Work in progress.** So far the ingestion service publishes simulated live matches to Kafka,
> the match service stores them in PostgreSQL and serves them over a REST API, the live
> gateway pushes them over WebSocket, and the prediction service predicts every match from Elo
> ratings and updates the prediction during the match. The comment service stores comments of logged-in
> users. A first website shows today's matches with their predictions and comments, and updates
> all of them live. Everything marked *planned* below is not built.

NextResultAI is a website for live and upcoming football and basketball results from around
the world, with AI predictions of final scores and user comments. Odds are shown only as
information: there are no betting features and no bookmaker links. The system is built as
event-driven microservices that communicate over Apache Kafka.

## Architecture

| Module | Responsibility | Status |
| --- | --- | --- |
| `libs/common-events` | Shared Kafka event contracts | in use |
| `libs/common-web` | Shared web code for the services | planned |
| `services/ingestion-service` | Fetches match data from external providers and publishes it as events | in use, with simulated matches |
| `services/match-service` | Stores and serves matches and results | in use |
| `services/odds-service` | Stores and serves odds, as information only | planned |
| `services/prediction-service` | Predicts results from Elo ratings, before and during the match | in use |
| `services/ai-insight-service` | Writes AI-generated match insights | planned |
| `services/comment-service` | User comments on matches | in use |
| `services/live-gateway` | Pushes live updates to browsers | in use |
| `services/notification-service` | User notifications | planned |
| `services/user-service` | User profiles and preferences | planned |
| `services/api-gateway` | Single entry point for the frontend | planned |
| `frontend` | Web application | in use |
| `infra` | Setup files for the local infrastructure | in use |
| `services/*/Dockerfile`, `frontend/Dockerfile` | Container images, started with Docker Compose | in use |
| `deploy` | Kubernetes and Helm files | planned |

Architecture decisions are recorded in [docs/adr](docs/adr).

## Tech stack

**In use:** Java 21, Spring Boot 4.2, Apache Kafka, Redis, PostgreSQL, Spring Data JPA, Flyway,
WebSocket (STOMP), springdoc-openapi, Maven (multi-module), Testcontainers, Docker Compose, nginx,
React with TypeScript, Vite, Vitest, GitHub Actions, Keycloak, Spring Security (OAuth2 resource server),
oidc-client-ts

**Planned:** Spring Cloud Gateway, Spring AI, Kubernetes with Helm

## How to build

You need JDK 21 and a running Docker, because the integration tests start Kafka, Redis and
PostgreSQL in containers. The Maven Wrapper downloads the right Maven version for you.

```bash
./mvnw clean verify
```

On Windows, use `mvnw.cmd` instead of `./mvnw`.

The frontend is built separately, see [Open the website](#open-the-website).

## Run everything in Docker

The quickest way to see the application. You need only Docker with Docker Compose, no JDK and no
Node.js:

```bash
cp .env.example .env         # once
docker compose --profile app up -d --build
```

Then open <http://localhost:8080>. The first build downloads the base images and all libraries, so it
can take 10 minutes or more. Later ones are much faster. The command returns when every container has
started, in the right order.

| Command | What it does |
| --- | --- |
| `docker compose --profile app ps` | Shows the state and health of every container |
| `docker compose --profile app logs -f match-service` | Follows the log of one service |
| `docker compose --profile app up -d --build` | Builds again after a code change, and replaces only what changed |
| `docker compose --profile app down` | Stops and removes all containers. The data is kept |

Without `--profile app`, Compose sees only the infrastructure: `docker compose up -d` starts Kafka,
Kafka UI, PostgreSQL, Redis and Keycloak for [local development](#start-everything-for-development), and
`docker compose down` leaves the containers of the application running.

nginx serves the website on port 8080 and forwards `/api` and `/ws` to the services. They are also
reachable directly, on the same ports as in development: 8081 to 8085. All ports are open only on your
own machine. Run the application either in Docker or with `scripts/dev.sh start`, never both: they use
the same data, and only one ingestion service may run.

On Linux or WSL, `./scripts/dev.sh docker up`, `docker down` and `docker logs [name]` do the same and check
this for you. There, `docker down` keeps the infrastructure running, and `docker down --all` does not.

The images are described in [ADR 11](docs/adr/0011-containers.md).

## CI/CD

[GitHub Actions](.github/workflows/ci.yml) checks every pull request and every push to `main`:

| Job | What it does |
| --- | --- |
| Backend | Builds all Java modules and runs all tests, with Kafka, Redis and PostgreSQL in containers |
| Frontend | Runs ESLint and the tests, checks the types and builds the website |
| Docker | Builds the six container images, only after both other jobs have passed |

A pull request only builds the images. A push to `main` also publishes them to GitHub Container Registry,
with the tags `latest` and the short commit sha:

```
ghcr.io/markogrozdanovic/nextresultai-ingestion-service
ghcr.io/markogrozdanovic/nextresultai-match-service
ghcr.io/markogrozdanovic/nextresultai-prediction-service
ghcr.io/markogrozdanovic/nextresultai-comment-service
ghcr.io/markogrozdanovic/nextresultai-live-gateway
ghcr.io/markogrozdanovic/nextresultai-frontend
```

A new push cancels the older run of the same pull request or of `main`. If the backend tests fail, their
reports are attached to the run for 7 days. There is no automatic deployment yet.

[Dependabot](.github/dependabot.yml) looks for updates of Maven and npm packages, GitHub Actions and
base images every week, and groups them into few pull requests.

The reasons are in [ADR 12](docs/adr/0012-ci-cd.md).

## Start everything for development

On Linux or WSL, `scripts/dev.sh` starts the infrastructure, builds the project, and runs all
services and the website in the background. You need Docker, JDK 21 and
[Node.js](#open-the-website).

```bash
cp .env.example .env         # once
./scripts/dev.sh start
```

Then open <http://localhost:5173>.

| Command | What it does |
| --- | --- |
| `./scripts/dev.sh start` | Starts everything and waits until each part is healthy. Skips what already runs |
| `./scripts/dev.sh status` | Shows the state of every service, and the URLs |
| `./scripts/dev.sh logs <name>` | Follows the log of one service, for example `match-service` |
| `./scripts/dev.sh restart <name>` | Builds and restarts one service, for example after a code change |
| `./scripts/dev.sh stop` | Stops the services and the website. The Docker containers keep running |
| `./scripts/dev.sh stop --all` | Also stops the Docker containers. The data is kept |

The names are `ingestion-service`, `match-service`, `live-gateway`, `prediction-service`,
`comment-service` and `frontend`. The script stops only processes that it started itself. Logs and PID files are in `.dev/`.

The next sections explain how to start each part by hand.

## Run locally

You need Docker with Docker Compose. Create your local settings, then start Kafka, Kafka UI,
PostgreSQL, Redis and Keycloak:

```bash
cp .env.example .env
docker compose up -d
```

Check the health of the containers. All five should show `healthy` after one or two
minutes:

```bash
docker compose ps
```

| Tool | Address on your machine | Address for containers |
| --- | --- | --- |
| Kafka | `localhost:19092` | `kafka:9092` |
| Kafka UI | <http://localhost:18080> | `kafka-ui:8080` |
| PostgreSQL | `localhost:15432` | `postgres:5432` |
| Redis | `localhost:16379` | `redis:6379` |
| Keycloak | <http://localhost:18081> | `keycloak:8080` |

If your `.env` is older than Keycloak, copy the three `KEYCLOAK_` variables for the port and the
administrator from `.env.example`.

Ports, users and passwords are set in `.env`. PostgreSQL has one database and one user per
service, for example `match_db` with `match_user`.

Stop the containers and keep the data:

```bash
docker compose down
```

Reset everything. This **deletes all local Kafka, PostgreSQL and Redis data**, with the users in
Keycloak:

```bash
docker compose down -v
docker compose up -d
```

PostgreSQL users, passwords and databases are created only when its volume is empty, so reset
the data after you change them in `.env`.

## Users and login

[Keycloak](https://www.keycloak.org) manages the users. The website sends them to its login page, and the
comment service checks its tokens. Keycloak starts with the infrastructure and imports the realm `nextresultai` from
[`infra/keycloak/nextresultai-realm.json`](infra/keycloak/nextresultai-realm.json), with two test users:

| User | Email | Password | Roles |
| --- | --- | --- | --- |
| `marko` | `marko@example.com` | `marko_local` | `user`, `admin` |
| `fan` | `fan@example.com` | `fan_local` | `user` |

These passwords are public. **Use them only on your own machine.**

| Page | Address |
| --- | --- |
| Login, registration and account | <http://localhost:18081/realms/nextresultai/account> |
| Admin console | <http://localhost:18081/admin>, with `KEYCLOAK_ADMIN` and `KEYCLOAK_ADMIN_PASSWORD` from `.env` |

Keycloak skips the import if the realm already exists. To apply a change in the file, delete the realm
`nextresultai` in the admin console, then run `docker compose restart keycloak`. This also **deletes all
registered users**.

The website needs the address of the realm and the id of its client. Both have the local values by default.
To change them, set `VITE_KEYCLOAK_URL` and `VITE_KEYCLOAK_CLIENT_ID` in `.env`, then start the dev server
again or build the image again. Change `VITE_KEYCLOAK_URL` together with `KEYCLOAK_PORT`.

The login flow and the token settings are described in [ADR 13](docs/adr/0013-identity-provider.md), the
login of the website in [ADR 15](docs/adr/0015-login-and-comments-in-the-website.md).

## Watch live match events

The ingestion service simulates football and basketball matches from several leagues. Start the
local infrastructure first, then the service:

```bash
./mvnw install -DskipTests    # once, and after changes in libs
./mvnw -pl services/ingestion-service spring-boot:run
curl http://localhost:8081/actuator/health
```

To see the events, open Kafka UI at <http://localhost:18080>, choose **Topics**, then a topic, and
open the **Messages** tab:

- `match-events`: kickoffs, goals and baskets, halftime, clock updates and final results
- `fixture-events`: upcoming matches

The message key is the match id, so a search for one id shows the whole life of that match. You
can also read the events in the terminal:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:9092 --topic match-events \
  --formatter-property print.key=true
```

The settings are in `services/ingestion-service/src/main/resources/application.yml`:

| Setting | Default | Meaning |
| --- | --- | --- |
| `nextresultai.provider` | `simulator` | Where the match data comes from |
| `nextresultai.ingestion.live-poll.interval` | `5s` | Pause between two live polls |
| `nextresultai.ingestion.fixture-sync.days-ahead` | `1` | Days to sync after today |
| `nextresultai.ingestion.fixture-sync.cron` | every hour | When to sync, in UTC; also runs at startup |
| `nextresultai.ingestion.catch-up.window` | `12h` | Overlap with the last catch-up; at the first one, how far back to look |
| `nextresultai.ingestion.catch-up.interval` | `1h` | Pause between two catch-ups; also runs at startup |
| `nextresultai.simulator.seed` | `42` | Another seed gives other matches |
| `nextresultai.simulator.speed` | `60` | 60 means that one real second is one game minute |
| `nextresultai.simulator.kickoff-interval` | `30s` | Real time between two kickoffs |
| `nextresultai.simulator.fixture-horizon` | `2h` | How long before kickoff a match is announced |

If the service was off for some hours, the catch-up publishes the start, score and end of the matches
that were played in that time, because it continues where the last catch-up ended. Only if Redis lost
its data, or to repair older matches, start the service once with a larger window, for example with
the environment variable `NEXTRESULTAI_INGESTION_CATCHUP_WINDOW=96h`.

At a lower speed matches take longer, so more of them are live at once. Increase the kickoff
interval as well.

## See the stored matches

The match service reads both topics and keeps the current state of every match in PostgreSQL.
Start it in a second terminal, after the ingestion service, which creates the topics:

```bash
./mvnw -pl services/match-service spring-boot:run
curl http://localhost:8082/actuator/health
```

Read them over the REST API, or try it in Swagger UI at <http://localhost:8082/swagger-ui.html>:

```bash
curl http://localhost:8082/api/matches/live
curl "http://localhost:8082/api/matches?sport=FOOTBALL&tz=Europe/Belgrade"
curl http://localhost:8082/api/matches/sim:1797723360    # use an id from the lists above
```

Live matches and single matches are cached in Redis for 3 seconds.

`date`, `sport` and `tz` are optional. The status `UNKNOWN` means that a match should have started
or ended long ago, but no update arrived. The catch-up of the ingestion service corrects this
after an outage.

While the database is down, the service waits and retries, so no event is lost. An event that can
never be stored, for example because of broken JSON, is moved to `match-events.DLT` or
`fixture-events.DLT` after a few retries. In Kafka UI, the headers of such a message show the error.

## See the predictions

The prediction service rates every team with Elo and predicts each match when it first sees it.
During the match, it updates the chances with the score and the clock. After a finished match, it
updates the ratings of both teams, once per match. Start it after the
ingestion service, which creates the topics:

```bash
./mvnw -pl services/prediction-service spring-boot:run
curl http://localhost:8084/actuator/health
```

Read the predictions and ratings over the REST API, or in Swagger UI at
<http://localhost:8084/swagger-ui.html>:

```bash
curl http://localhost:8084/api/predictions/sim:1797723360    # use an id from the match service
curl http://localhost:8084/api/predictions/sim:1797723360/timeline
curl "http://localhost:8084/api/predictions?matchIds=sim:1797723360,sim:1797723390"
curl "http://localhost:8084/api/ratings?sport=FOOTBALL&limit=10"
```

A prediction looks like this. In basketball, `draw` is always 0:

```json
{
  "matchId": "sim:1797723360",
  "sport": "FOOTBALL",
  "probabilities": {"homeWin": 0.46, "draw": 0.26, "awayWin": 0.28},
  "expectedScore": {"home": 1.49, "away": 1.12},
  "mostLikelyScore": {"home": 1, "away": 1},
  "ratings": {"home": 1508.3, "away": 1491.7},
  "modelVersion": "elo-poisson-v1",
  "createdAt": "2026-12-19T14:00:00Z",
  "live": {
    "occurredAt": "2026-12-19T16:07:30Z",
    "trigger": "SCORE_CHANGED",
    "probabilities": {"homeWin": 0.81, "draw": 0.16, "awayWin": 0.03},
    "expectedScore": {"home": 2.43, "away": 1.32},
    "mostLikelyScore": {"home": 2, "away": 1}
  }
}
```

The first part is the prediction before the match, which never changes. `live` is the latest one
during or after the match, and `null` before it. The timeline is a list of all live predictions,
oldest first. A new one is stored after every score or status change, or when the clock has moved a
probability by at least 2 percentage points. Each one is also sent to the Kafka topic
`prediction-events`.

The request with `matchIds` returns the latest prediction of up to 100 matches: the live one if there
is one, otherwise the one before the match, with `occurredAt` set to `null`. Unknown ids are left out.

Every team starts at 1500, so the first predictions are all alike. They differ more after each
team has played a few matches. The model and its limits are described in
[ADR 10](docs/adr/0010-prediction-model.md), and all its constants are in `ModelParameters`.

## Write comments

The comment service stores comments on matches in PostgreSQL. Everyone may read them. To write one, a user
needs an access token of Keycloak with the role `user`:

```bash
./mvnw -pl services/comment-service spring-boot:run
curl http://localhost:8085/actuator/health
curl "http://localhost:8085/api/comments?matchId=sim:1797723360&limit=20"
```

| Request | Who | What it does |
| --- | --- | --- |
| `GET /api/comments?matchId=&cursor=&limit=20` | everyone | Comments on one match, newest first |
| `POST /api/comments` with `{"matchId": "...", "text": "..."}` | role `user` | Writes a comment of 1 to 500 characters |
| `DELETE /api/comments/{id}` | the author or an `admin` | Deletes a comment. It stays in the list without its text |

```json
{
  "comments": [
    {
      "id": 42,
      "matchId": "sim:1797723360",
      "author": {"id": "8d1f6a52-3c0e-4b7d-9f21-6a5b4c3d2e1f", "name": "fan"},
      "text": "What a goal!",
      "createdAt": "2026-12-19T16:07:30Z",
      "deleted": false
    }
  ],
  "nextCursor": 42
}
```

Send `nextCursor` as `cursor` to get the next page. It is `null` on the last one. `text` is plain text that
can contain anything, so show it as text and never as HTML.

A user may write 5 comments per minute. After that, the answer is 429, and the header `Retry-After` has the
seconds to wait. All errors are problem details. Each new or deleted comment is also sent to the Kafka topic
`comment-events`.

Keycloak gives tokens only to the website, so [the website](#open-the-website) is the easiest way to write a
comment. With a token, you can also use Swagger UI at <http://localhost:8085/swagger-ui.html>. The reasons are
in [ADR 14](docs/adr/0014-comment-service.md).

## Open the website

You need Node.js 26 or newer. Start the ingestion service, the match service, the prediction service, the
comment service and the live gateway first, then the frontend in another terminal:

```bash
cd frontend
npm install    # once, and after changes in package.json
npm run dev
```

Open <http://localhost:5173>. The page shows the live matches first, then the other matches of the day by
league, in your time zone. The sidebar filters by live matches, sport or league, the search by team or
league, and the date strip changes the day. Scores, clocks and statuses change on screen as the live
gateway pushes them. The dot in the top right corner shows the connection, with a tooltip:
**Connecting…** until the first connect, **Connected**, or **Reconnecting…** after the connection was
lost. Without a connection, the page loads the matches every 30 seconds instead, and it reconnects by
itself.

The thin line under a match shows the chances of a home win, a draw and an away win. It moves during the
match. Upcoming matches show the chance of their favorite. Click a match, or use the arrow keys and Enter,
for the details: the win probability in numbers, the expected final score and how the home team's chance
changed over time. Esc closes them, and `/` jumps to the search. Without the prediction service, the page
works as before and only these parts are missing.

The details also show the comments on the match, newest first. New and deleted ones appear live. To write one,
click **Sign in**, for example as `fan` with the password `fan_local`. You come back to the same match. You can
delete your own comments, and an administrator such as `marko` can delete all of them. The menu under your name
has your Keycloak account and **Sign out**. The tokens are only in memory. After a reload, the page gets new
ones in the background, as long as Keycloak remembers the login (8 hours). If the login ends while you write,
the page asks you to sign in again and keeps your text.

The dev server forwards `/api/predictions` to the prediction service on port 8084, `/api/comments` to the
comment service on port 8085, the rest of `/api` to the match service on port 8082, and `/ws` to the live
gateway on port 8083.

| Command | What it does |
| --- | --- |
| `npm run dev` | Starts the dev server on port 5173 |
| `npm test` | Runs the tests once |
| `npm run lint` | Checks the code with ESLint |
| `npm run build` | Checks the types and builds the static files into `dist` |

## Receive live updates

The live gateway pushes every message of `match-events`, `prediction-events` and `comment-events` to the
connected browsers. Start it in another terminal, after the ingestion service, the prediction service and
the comment service, which create the topics:

```bash
./mvnw -pl services/live-gateway spring-boot:run
curl http://localhost:8083/actuator/health
```

Connect a STOMP client, for example `@stomp/stompjs`, to `ws://localhost:8083/ws` and subscribe:

| Destination | Receives |
| --- | --- |
| `/topic/matches/live` | Updates of all live matches |
| `/topic/matches/{matchId}` | Updates of one match, for example `/topic/matches/sim:1797723360` |
| `/topic/predictions/live` | Changed predictions of all live matches |
| `/topic/predictions/{matchId}` | Changed predictions of one match |
| `/topic/comments/{matchId}` | New and deleted comments on one match |

Each match update is JSON with the full state to display:

```json
{
  "matchId": "sim:1797723360",
  "type": "SCORE_CHANGED",
  "sport": "FOOTBALL",
  "league": "Premier League",
  "homeTeam": "Arsenal",
  "awayTeam": "Chelsea",
  "homeScore": 2,
  "awayScore": 1,
  "status": "LIVE",
  "clock": "67'",
  "occurredAt": "2026-12-19T16:07:30Z"
}
```

A prediction is the unchanged `PredictionEvent` from Kafka, for example with `homeWin`, `draw`,
`awayWin` and `expectedHomeScore`. A comment is the unchanged `CommentEvent`, with the type `COMMENT_CREATED`
or `COMMENT_DELETED`.

There is no replay: load the current state from the match service, the prediction service and the comment
service first, then apply the updates.
Clients can only subscribe. One that sends a message is disconnected.

Only websites listed in `nextresultai.live-gateway.allowed-origins` may connect. The default is
`http://localhost:5173`, the Vite dev server. Separate several origins with commas. In Docker,
`docker-compose.yml` also allows port 8080.
