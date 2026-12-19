# NextResultAI

> **Work in progress.** Only the project skeleton exists so far. There are no business
> features yet, and everything marked *planned* below is not built.

NextResultAI is a website for live and upcoming football and basketball results from around
the world, with AI predictions of final scores and user comments. Odds are shown only as
information: there are no betting features and no bookmaker links. The system is built as
event-driven microservices that communicate over Apache Kafka.

## Architecture

| Module | Responsibility | Status |
| --- | --- | --- |
| `libs/common-events` | Shared Kafka event contracts | skeleton |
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
| `deploy` | Docker Compose, Kubernetes and Helm files | planned |

Architecture decisions are recorded in [docs/adr](docs/adr).

## Tech stack

**In use:** Java 21, Spring Boot 4.2, Maven (multi-module)

**Planned:** Apache Kafka, PostgreSQL with Flyway, Redis, Keycloak, Spring Cloud Gateway,
Spring AI, React with TypeScript, Docker Compose, Testcontainers, GitHub Actions, Kubernetes
with Helm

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
