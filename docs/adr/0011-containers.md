# 11. Containers

Date: 2026-12-24

## Status

Accepted

## Context

To see the application, a visitor of this project needed a JDK, Node.js and a script that works only on
Linux or WSL. It should run with one Docker command. A later deployment to Kubernetes needs images too.

## Decision

### One image per service, built in Docker

Every service has its own `Dockerfile` next to its `pom.xml`. The first stage builds the jar with the
Maven wrapper, and the second one has only a Java runtime and the application. No tools are needed on
the host. The build context is the project root, because every service needs `libs/common-events` and
the POM files of all modules.

- A BuildKit cache mount keeps the Maven repository between builds and shares it between the services.
  It is locked, because Maven does not protect its repository from a second process. So the Maven steps
  run one after another, even when Compose builds all images at once.
- The jar is split into the layers of Spring Boot. The libraries are most of the size and rarely
  change. After a code change, only the small application layer is new.
- The base images are Temurin and Node.js on Alpine Linux, with exact versions, so that a build next
  month gives the same result. Alpine also has `wget`, which the health check needs.
- The process runs as the user 10001, not as root.
- The tests are not part of the image build. The integration tests start containers themselves, which
  does not work inside a build. They must run before it.

The four Dockerfiles differ only in the name and the port. We rejected one shared file with build
arguments: each image could no longer be read or changed on its own. We rejected the image build of the
Spring Boot plugin (buildpacks) and Jib, because they hide the steps and need a JDK on the host.

### Memory

Each Java container may use 768 MB, and the heap 75% of that. Without a limit, 75% would mean 75% of the
whole machine for every service. The rest is for classes, threads and buffers. After an
`OutOfMemoryError` the JVM exits and Docker starts it again, because a half-working service is worse than
a restart.

### nginx for the website

The frontend image has only the static files and nginx, without Node.js. nginx also takes over the job of
the Vite proxy: `/api/predictions` goes to the prediction service, the rest of `/api` to the match service
and `/ws` to the live gateway. The browser still sees only one origin, so the services need no CORS.

- nginx asks the DNS server of Docker again for the address of a service. By default it does so only at
  its start, and would answer 502 after a service got a new container.
- A quiet WebSocket stays open for an hour instead of one minute, because the gateway sends no heartbeats.
- Files with a hash in their name are cached forever, `index.html` never.

The planned API gateway can later replace these routes.

### A profile in the existing Compose file

The application is in `docker-compose.yml` with the profile `app`. `docker compose up -d` still starts only
the infrastructure, and `docker compose --profile app up -d --build` starts everything. We rejected a second
Compose file, because the application depends on the health of the infrastructure.

The settings inside Docker are environment variables in the Compose file. They replace the values in
`application.yml`, so there is no Docker profile in Spring and no change in the code.

A container starts only when everything it needs is healthy. The ingestion service comes first, because it
creates the topics. The live gateway waits for the prediction and the comment service for the same reason: a Kafka client
that does not find a topic looks for it again only after 5 minutes.

The services use the same host ports as with `scripts/dev.sh`, and the same data. Only one ingestion service
may run (ADR 4), so the script refuses to start one way while the other one runs.

## Consequences

- One command runs the whole application on any machine with Docker. The first build takes minutes.
- `docker compose down` without the profile does not stop the application. The profile must be named.
- Nothing stops someone from starting Docker by hand while the services run as processes. Usually the
  ports are then in use and the start fails, but only the script really checks it.
- The routes exist twice, in `vite.config.ts` and `frontend/nginx.conf`. No test finds a difference.
- The base images get security updates only when somebody changes their versions.
- A new module needs no change in the other Dockerfiles, but a new service needs its own.
- This is still not a production setup: there is no TLS, the passwords in `.env.example` are public, and
  Kafka has one node.
