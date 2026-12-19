# 2. Local infrastructure with Docker Compose

Date: 2026-12-19

## Status

Accepted

## Context

The services will need Kafka, PostgreSQL and Redis during development. Every developer should
get the same versions and settings with one command, without installing these tools on the
machine. The machine may already run other projects that use the default ports.

## Decision

We will run the local infrastructure with one `docker-compose.yml` in the project root. Image
versions are pinned, data is kept in named volumes, and ports are published only on
`127.0.0.1`. Settings come from a `.env` file that is not committed. `.env.example` lists every
variable with a local default.

### Kafka in KRaft mode

Kafka runs as a single node that is both broker and controller. Kafka 4 removed ZooKeeper, so
KRaft is the only mode, and it needs only one container. Containers connect to `kafka:9092` and
applications on the host to `localhost:19092`, because a Kafka client must be able to reach the
address that the broker advertises.

Automatic topic creation is disabled. Services create their topics explicitly, so a misspelled
topic name fails instead of creating a new topic with default settings.

### One PostgreSQL with a database per service

One PostgreSQL server holds a separate database and user for each service that stores data, and
one for Keycloak. A user can connect only to its own database, so services cannot share tables
by accident and must communicate through events or APIs.

We rejected one PostgreSQL container per service, because eight servers use more memory and
ports without giving better data separation during development. We rejected one shared database
with a schema per service, because it makes queries across services too easy.

### Shifted ports

Each host port is the default port plus 10000: 19092, 18080, 15432 and 16379. This avoids
conflicts with other containers and local installations. Each port can be changed in `.env`.

## Consequences

- One command starts the same infrastructure on every machine.
- A single Kafka node has no replication, so broker failures cannot be tested locally.
- All services share one PostgreSQL server locally, so they stop together if it stops.
  A service can still move to its own server by changing its connection settings.
- The PostgreSQL init script runs only on an empty volume. Adding a database later requires
  resetting the data or running the SQL by hand.
- Developers must remember that the ports differ from the usual defaults.
- This setup is for development only. Its passwords are public and its traffic is not encrypted.
