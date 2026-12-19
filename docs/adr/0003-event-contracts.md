# 3. Event contracts

Date: 2026-12-19

## Status

Accepted

## Context

The services communicate through events on Kafka. Producers and consumers must agree on topic
names, record keys and the JSON format. Services are deployed separately, so a new producer may
send events to an old consumer, and topics may still hold events in an older format.

## Decision

### One shared module

The event records, topic names and JSON mapper live in `libs/common-events`. It depends on
Jackson but not on Spring. Services read and write events only through `EventJson`, so the
format does not depend on the settings of a single service.

We rejected two alternatives:

- **Each service defines its own copy.** This gives looser coupling, but the copies can drift
  apart, and the compiler cannot notice it.
- **Avro or Protobuf with a schema registry.** This checks compatibility automatically, but adds
  another server and code generation. That is too much for the current size of the system, where
  all services are written in Java and live in one repository.

### Full snapshots

Every `MatchEvent` carries a complete `MatchSnapshot`, not only the changed fields. A consumer
can handle an event without earlier events and without calling another service. A lost or
repeated event does less harm, because the next one contains the full state again.

The record key is always the `matchId`, so all events of one match in a topic stay in order.
Kafka does not guarantee order between `fixture-events` and `match-events`.

### Versioning

Every event has a `version`, which starts at 1 and applies to the whole JSON format.

| Change | Compatible | What to do |
| --- | --- | --- |
| Add an optional field | yes | Keep the version, update the contract file |
| Add an enum value | only for updated consumers | Update all consumers before a producer sends it |
| Add a required field | no | New version |
| Remove, rename or retype a field | no | New version |

Unknown fields are ignored. Unknown enum values are rejected, because a consumer cannot handle
a status or event type that it does not know.

For a new version we increase `MatchEvent.CURRENT_VERSION`, add a new contract file and describe
in a new ADR how consumers handle both versions. `EventJson` does not check the version today,
because only one exists.

`MatchEventContractTest` compares the format with a fixed JSON file in both directions, so an
accidental change fails the build.

## Consequences

- Producers and consumers use the same types, and the compiler finds most mistakes.
- Invalid events fail when they are created or read. Consumers must handle events that cannot be
  read, so that one bad message does not block a partition.
- All services depend on this module, so a breaking change affects all of them.
- Snapshots make messages larger than changes alone. At a few hundred bytes per event this is
  acceptable.
- A consumer that needs the exact change must compare the snapshot with its own stored state.
