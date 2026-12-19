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
- `docker-compose.yml`, `.env.example`: local infrastructure for development.
- `infra/postgres/init`: script that creates one database and user per service.
- `docs/adr`: architecture decision records.

Planned, created only when a step asks for them:

- `libs/common-web`
- `services/`: `match-service`, `odds-service`, `prediction-service`, `ai-insight-service`,
  `comment-service`, `live-gateway`, `notification-service`, `user-service`, `api-gateway`
- `frontend/`, `deploy/`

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
  Create new events with `MatchEvent.create(...)`.
- Use the topic names from `Topics`. The record key is always the `matchId`.
- `matchId` is prefixed with the provider, for example `api-football:1035045` or `sim:7`.
- `homeScore` and `awayScore` are both set or both null. Null means "no score yet", not 0.
- Read and write event and snapshot JSON only with `EventJson`, never with another mapper.
- Adding an optional field is compatible. Removing, renaming or retyping a field, or adding a
  required one, is breaking: increase `MatchEvent.CURRENT_VERSION` and write an ADR.
- A new enum value breaks old consumers. Update all consumers before a producer sends it.
- If `MatchEventContractTest` fails, the JSON format changed. Do not edit the files in
  `src/test/resources/contracts` just to make it pass. Decide first if the change is compatible.

## Ingestion rules

See `docs/adr/0004-ingestion-change-detection.md`.

- A new data provider implements `SportsDataProvider` in its own `adapter` package and is
  selected with `nextresultai.provider`.
- `MatchChangeDetector` alone decides which events are sent. Keep it free of Spring and I/O.
- Publish first, then save the state in Redis. Events are delivered at least once.
- Redis keys start with `ingest:`: `ingest:match:<matchId>` (2 days) and `ingest:live-matches`.
- The service that publishes to a topic creates it with a `NewTopic` bean.
- All jobs run on one scheduler thread, and only one instance of the service may run.
- The simulator keeps no state: a match depends only on seed, kickoff time and current time.

## Commands

```bash
./mvnw clean verify                                      # build and test everything, needs Docker
./mvnw test                                              # tests only
./mvnw -pl services/ingestion-service -am verify         # one module and what it depends on
./mvnw install -DskipTests                               # before spring-boot:run, after changes in libs
./mvnw -pl services/ingestion-service spring-boot:run    # run a service
```

## Local infrastructure

```bash
cp .env.example .env         # once, before the first start
docker compose up -d --wait  # start and wait until everything is healthy
docker compose ps            # status
docker compose down          # stop, keep data
docker compose down -v       # stop and delete all data, ask the user first
```

| Tool | Host | Inside the Compose network |
| --- | --- | --- |
| Kafka | `localhost:19092` | `kafka:9092` |
| Kafka UI | `localhost:18080` | `kafka-ui:8080` |
| PostgreSQL | `localhost:15432` | `postgres:5432` |
| Redis | `localhost:16379` | `redis:6379` |

- Host ports are the defaults plus 10000. Keep this rule for new tools.
- Kafka does not create topics automatically. Services must create them explicitly.
- Each service uses only its own database, for example `match_db` with `match_user`.
- The PostgreSQL init script runs only when the data volume is empty.
- Add every new variable to `.env.example`.
