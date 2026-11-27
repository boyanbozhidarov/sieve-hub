# Sieve Hub — Agent Guide

## Maintaining this document
This file is maintained by AI agents. Keep it up to date **automatically**, without being asked.
It covers the project in `./` and its subdirectories, except those that have their own guide
(see *Where to write*).

### When to update
Update this file in the same task, right after any of these happens:
- you debugged something that took several attempts, or reading the code corrected a wrong assumption;
- you traced a flow across 3+ files, or ran commands, to find out how something works;
- you discovered a non-standard command, convention, invariant, or the reason behind a decision;
- you read an entry here that contradicts the code — fix or delete it now.

### What to add — every test must pass
1. **One-step test:** an agent that does not yet know which file matters would NOT find it with one
   search or by reading the one obvious file (manifest, compose file, README). Otherwise do not add it.
2. **Evidence test:** the entry names the file(s) or command it comes from (`path/to/file`).
   No pointer → no entry.
3. **Budget:** this file stays under **80 lines**. If adding would exceed it, first trim or move
   entries — never add on top.

Do not add: anything evident from names or signatures, standard framework behavior, README content,
restated code, volatile details (line numbers, counts, temporary state). Keep entries to 1–2 lines,
pointers instead of copied code.

- Bad: "Services live in `src/services/`." — evident from the tree.
- Bad: "Run `npm test` to run the tests." — one search in `package.json`.
- Good: "`npm test` needs the DB container up (`make db`); otherwise tests hang ~2 min without
  output — see `jest.setup.ts`."

### Where to write
This file is part of a network of agent guides (root: this file).
- **Pointer test:** if every `path/...` pointer of an entry lies inside one subproject that has a
  guide, the entry belongs in that guide — never here. Knowledge that names two or more subprojects
  (contracts between them, end-to-end flows, shared config, root-level build/compose/CI, repo-wide
  conventions) goes into the root guide. If unsure, write to the subproject guide.
- A subproject-specific item whose subproject has no guide goes under `### <path>/` in
  `## Overview` of the nearest parent guide; suggest creating a guide for it once it grows.
- An entry in the wrong file is moved, never duplicated.
- When a guide is added or removed, or its scope changes, update its row in the `## Subprojects`
  table of its nearest parent guide.

## Subprojects
**Before planning, reading or changing anything under a path below, read its guide first** (unless
it is already in your context). Reason: these guides are NOT loaded up front, and planning without
them causes wrong assumptions. For tasks spanning several subprojects, read each affected guide.
Do not inline or import them (e.g. Claude Code `@path`) — that loads them eagerly every session and
defeats the network.

| Path | Guide | Read when |
|---|---|---|
| `sieve-hub-client-isolation-java/` | [CLAUDE.md](sieve-hub-client-isolation-java/CLAUDE.md) | `app.client_id` / RLS setting, `ClientContext.runAs` / thread propagation, transaction manager, Vault Transit / `ClientCrypto`, `sieve.isolation.*` properties |
| `sieve-hub-api-java/` | [CLAUDE.md](sieve-hub-api-java/CLAUDE.md) | JWT / login / registration, REST endpoints, Flyway migrations / new tables, DB roles, Testcontainers tests |
| `sieve-hub-classifier-java/` | [CLAUDE.md](sieve-hub-classifier-java/CLAUDE.md) | LangChain4j / LLM prompts, prompt injection / untrusted content, `read_body` / verdict validation, `-Pllm` corpus suite |

## Overview
- Design source of truth: `../PROJECT_PLAN.md` (§1.9); contracts/ingestion/notification dirs are empty placeholders.

## Build, run & test
- No aggregator pom: modules build alone. api pins client-isolation (`sieve-hub-client-isolation.version`
  in its `pom.xml`) → `mvn install` in `sieve-hub-client-isolation-java` first and after each change.

## Architecture & key flows
- Tenant isolation: JWT `sub` → `ClientContextFilter` (api) → `ClientContext` ThreadLocal →
  `ClientScopedJpaTransactionManager` (isolation) `set_config('app.client_id', …, true)` at tx begin
  → RLS policies in api `db/migration/V1__clients_and_mailboxes.sql`.
- Planned (§2.10): ingestion stores encrypted mail + ids-only events; classifier decrypts, checks mailbox owner.

## Conventions & invariants
- Every client table: `client_id`, RLS with `FORCE`, app role that owns nothing and has no `BYPASSRLS`,
  migrations by a separate role; one schema per service; foreign resources → 404 like missing ones
  (plan §2.10, `01-api-roles.sh`). Module dirs end in `-java`.
- MapStruct mappers go in each module's `mapper/` package; processor order lombok → `lombok-mapstruct-binding` → mapstruct (`pom.xml`).

## Gotchas
Plan vs code: envelope encryption planned, code uses a per-client Vault Transit key directly
(`ClientCrypto.java`); §4 "open" Maven/Vault already chosen; `SET LOCAL` in plan = `set_config(..., true)`
in code; isolation-lib propagation, client-scoped Redis keys, mailbox-ownership check not built yet.
