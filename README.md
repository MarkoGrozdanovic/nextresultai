# NextResultAI

> **Work in progress.** Only the project skeleton, the local
> infrastructure and the shared event contracts exist so far. There are no business features yet, and everything marked
> *planned* below is not built.

NextResultAI is a website for live and upcoming football and basketball results from around
the world, with AI predictions of final scores and user comments. Odds are shown only as
information: there are no betting features and no bookmaker links. The system is built as
event-driven microservices that communicate over Apache Kafka.

## Architecture

| Module | Responsibility | Status |
| --- | --- | --- |
| `libs/common-events` | Shared Kafka event contracts | in use |
| `libs/common-web` | Shared web code for the services | planned |
| `services/ingestion-service` | Fetches match data from external providers and publishes it as events | skeleton |
| `services/match-service` | Stores and serves matches and results | planned |
| `services/odds-service` | Stores and serves odds, as information only | planned |
| `services/prediction-service` | Predicts final scores | planned |
| `services/ai-insight-service` | Writes AI-generated match insights | planned |
| `services/comment-service` | User comments on matches | planned |
| `services/live-gateway` | Pushes live updates to browsers | planned |
| `services/notification-service` | User notifications | planned |
| `services/user-service` | User profiles and preferences | planned |
| `services/api-gateway` | Single entry point for the frontend | planned |
| `frontend` | Web application | planned |
| `infra` | Setup files for the local infrastructure | in use |
| `deploy` | Kubernetes and Helm files | planned |

Architecture decisions are recorded in [docs/adr](docs/adr).

## Tech stack

**In use:** Java 21, Spring Boot 4.2, Maven (multi-module), Docker Compose

**Running locally, not used by a service yet:** Apache Kafka, PostgreSQL, Redis

**Planned:** Flyway, Keycloak, Spring Cloud Gateway, Spring AI, React with TypeScript,
Testcontainers, GitHub Actions, Kubernetes with Helm

## How to build

You need JDK 21. The Maven Wrapper downloads the right Maven version for you.

```bash
./mvnw clean verify
```

On Windows, use `mvnw.cmd` instead of `./mvnw`.

To run the ingestion service and check that it is healthy:

```bash
./mvnw -pl services/ingestion-service spring-boot:run
curl http://localhost:8081/actuator/health
```

## Run locally

You need Docker with Docker Compose. Create your local settings, then start Kafka, Kafka UI,
PostgreSQL and Redis:

```bash
cp .env.example .env
docker compose up -d
```

Check the health of the containers. All four should show `healthy` after about a minute:

```bash
docker compose ps
```

| Tool | Address on your machine | Address for containers |
| --- | --- | --- |
| Kafka | `localhost:19092` | `kafka:9092` |
| Kafka UI | <http://localhost:18080> | `kafka-ui:8080` |
| PostgreSQL | `localhost:15432` | `postgres:5432` |
| Redis | `localhost:16379` | `redis:6379` |

Ports, users and passwords are set in `.env`. PostgreSQL has one database and one user per
service, for example `match_db` with `match_user`.

Stop the containers and keep the data:

```bash
docker compose down
```

Reset everything. This **deletes all local Kafka, PostgreSQL and Redis data**:

```bash
docker compose down -v
docker compose up -d
```

PostgreSQL users, passwords and databases are created only when its volume is empty, so reset
the data after you change them in `.env`.
