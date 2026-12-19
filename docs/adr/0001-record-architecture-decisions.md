# 1. Record architecture decisions

Date: 2026-12-19

## Status

Accepted

## Context

NextResultAI will grow into several services with many technology and design choices. The code
shows what was chosen, but not why, or which alternatives were rejected. Without a record, the
reasons are lost, and later changes may repeat or undo earlier decisions by accident.

## Decision

We will record every architecturally significant decision as an Architecture Decision Record
(ADR), in the format described by Michael Nygard in
[Documenting Architecture Decisions](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).

- ADRs are Markdown files in `docs/adr`, named `NNNN-short-title.md` and numbered in order.
- Each ADR has a status, context, decision and consequences.
- An accepted ADR is not rewritten. If a decision changes, a new ADR replaces it, and the old
  one is marked as superseded.

## Consequences

- Anyone reading the repository can see why the system looks the way it does.
- Decisions are reviewed and versioned together with the code they affect.
- Each significant decision costs some extra writing time.
