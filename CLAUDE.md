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
- `services/ingestion-service`: Spring Boot app, port 8081.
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

## Commands

```bash
./mvnw clean verify                                      # build and test everything
./mvnw test                                              # tests only
./mvnw -pl services/ingestion-service -am verify         # one module and what it depends on
./mvnw -pl services/ingestion-service spring-boot:run    # run a service
```
