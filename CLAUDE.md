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
3. **Budget:** this file stays under **80 lines**. If adding would exceed it, first trim or move entries — never add on top.

Do not add: anything evident from names or signatures, standard framework behavior, README content,
restated code, volatile details (line numbers, counts, temporary state). Keep entries to 1–2 lines,
pointers instead of copied code.

- Bad: "Services live in `src/services/`." — evident from the tree.
- Bad: "Run `npm test` to run the tests." — one search in `package.json`.
- Good: "`npm test` needs the DB container up (`make db`); otherwise tests hang ~2 min without
  output — see `jest.setup.ts`."

### Where to write
This file is part of a network of agent guides (root: this file).
- **Pointer test:** if every `path/...` pointer of an entry lies inside one subproject with a guide, it belongs there —
  never here. Knowledge naming two or more subprojects (contracts between them, end-to-end flows, shared config,
  root-level build/compose/CI, repo-wide conventions) goes into the root guide. If unsure, use the subproject guide.
- A subproject-specific item whose subproject has no guide goes under `### <path>/` in
  `## Overview` of the nearest parent guide; suggest creating a guide for it once it grows.
- An entry in the wrong file is moved, never duplicated.
- When a guide is added, removed or rescoped, update its row in `## Subprojects` of its nearest parent guide.
- **Public files:** guides, READMEs, `PROJECT_PLAN.md` and the YouTrack board are public. Personal or machine-specific
  facts go only into the gitignored, optional [`CLAUDE.local.md`](CLAUDE.local.md) (read it if present, never copy out).

## Subprojects
**Before planning, reading or changing anything under a path below, read its guide first** (unless it is already in
your context). Reason: these guides are NOT loaded up front, and planning without them causes wrong assumptions. For
tasks spanning several subprojects, read each affected guide. Do not inline or import them (e.g. Claude Code `@path`)
— that loads them eagerly every session and defeats the network.

| Path | Guide | Read when |
|---|---|---|
| `sieve-hub-client-isolation-java/` | [CLAUDE.md](sieve-hub-client-isolation-java/CLAUDE.md) | `app.client_id` / RLS setting, `ClientContext.runAs` / thread propagation, transaction manager, Vault Transit / `ClientCrypto`, message consumers / `ClientMessageExecutor`, `sieve.isolation.*` properties |
| `sieve-hub-api-java/` | [CLAUDE.md](sieve-hub-api-java/CLAUDE.md) | JWT / login / registration, REST endpoints, Flyway migrations / new tables, DB roles, outbox / RabbitMQ publishing, `api_read` views, Testcontainers tests |
| `sieve-hub-classifier-java/` | [CLAUDE.md](sieve-hub-classifier-java/CLAUDE.md) | LangChain4j / LLM prompts, prompt injection / untrusted content, `read_body` / verdict validation, `-Pllm` corpus suite |

## Build, run & test
- No aggregator pom: `mvn install` contracts → client-isolation → then api, after every lib change.
- `.env` (names in `.env.example`) feeds compose and the classifier. New compose service: own `postgres-init` mount,
  `docker/rabbitmq-init` user, `docker/vault-init` policy + token; ports only in `docker-compose.override.yml`.

## Architecture & key flows (design source of truth: `PROJECT_PLAN.md` §1.9, §1.10)
- Tenant isolation: JWT `sub` → api `ClientContextFilter` → `ClientContext` → isolation `ClientScopedJpaTransactionManager`
  `set_config('app.client_id', …, true)` at tx begin → RLS policies (api `db/migration/V1__clients_and_mailboxes.sql`).
- Messaging: api `MailboxService` → `api.outbox` (same tx) → `OutboxRelayService` → `sieve.api`, key = contracts
  `MessageTypeEnum.routingKey()`; consumers use isolation `ClientMessageExecutor` (none yet, no queues/DLQ declared).

## Conventions & invariants
- Every client table: `client_id`, RLS `FORCE`, app role owning nothing without `BYPASSRLS`, separate migration
  role; one schema per service; foreign resources → 404 like missing ones (plan §2.10, `01-api-roles.sh`).
- Layered packages: `controller service repository mapper exception model/{dto/<feature>,entity,enums}`, `*Entity`.
- Tickets: public YouTrack [board](https://boyanbozhidarov.youtrack.cloud/agiles/218-1/current) (`SH`); commit `SH-<n> …`,
  branch `task/SH-<n>-<slug>`, PR title with the key; Phase 2: task PRs into `epic/SH-14-imap-pipeline`, one epic PR to `main`.
- Logs: ids/counts only — never mail content, credentials, tokens, prompts (no-secrets tests: api `NoSecretsInLogsTest`);
  extra data as key-values (`log.atWarn().addKeyValue`), MDC keys only from isolation `logging/MdcKeys`; ERROR = needs a
  human, stack trace once; ECS JSON via profile `docker` (`application-docker.yml`, set in each Dockerfile).
- Plan vs code: per-client Vault Transit key, not envelope encryption (`ClientCrypto.java`); §4 Maven/Vault chosen;
  `SET LOCAL` = `set_config(..., true)`; no Redis yet; read views owner-rights, not `security_invoker` (api `V3__*.sql`).

## Temporary — fix at the right implementation stage, then delete this section
- `sieve_mailbox_reader_app` (api `postgres-init/01-api-roles.sh`, `mailbox_reader_role` in api `application.yml`): move to mailbox-reader's init.
