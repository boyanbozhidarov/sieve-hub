# sieve-hub-client-isolation — Agent Guide

## Maintaining this document
This file is maintained by AI agents. Keep it up to date **automatically**, without being asked.
It covers the project in `sieve-hub-client-isolation-java/` and its subdirectories, except those that have their own guide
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
3. **Budget:** this file stays under **120 lines**. If adding would exceed it, first trim or move
   entries — never add on top.

Do not add: anything evident from names or signatures, standard framework behavior, README content,
restated code, volatile details (line numbers, counts, temporary state). Keep entries to 1–2 lines,
pointers instead of copied code.

- Bad: "Services live in `src/services/`." — evident from the tree.
- Bad: "Run `npm test` to run the tests." — one search in `package.json`.
- Good: "`npm test` needs the DB container up (`make db`); otherwise tests hang ~2 min without
  output — see `jest.setup.ts`."

### Where to write
This file is part of a network of agent guides (root: `../CLAUDE.md`).
- **Pointer test:** if every `path/...` pointer of an entry lies inside one subproject that has a
  guide, the entry belongs in that guide — never here. Knowledge that names two or more subprojects
  (contracts between them, end-to-end flows, shared config, root-level build/compose/CI, repo-wide
  conventions) goes into the root guide. If unsure, write to the subproject guide.
- A subproject-specific item whose subproject has no guide goes under `### <path>/` in
  `## Overview` of the nearest parent guide; suggest creating a guide for it once it grows.
- An entry in the wrong file is moved, never duplicated.
- Personal or machine-specific facts never go here — see *Public files* in the root guide.
- When a guide is added or removed, or its scope changes, update its row in the `## Subprojects`
  table of its nearest parent guide.

## Parent guide
Cross-cutting knowledge lives in [../CLAUDE.md](../CLAUDE.md). Depending on the host it may
already be in your context; if it is not, **read it before tasks that touch other subprojects or
shared contracts**. Do not inline or import it (e.g. Claude Code `@path`).

## Build, run & test
- Plain jar, no repackaging: the pom imports the Spring Boot BOM instead of using
  `spring-boot-starter-parent` (`pom.xml`). Consumers resolve it from the local repo, so run
  `mvn install` here after every change before building them.
- Tests need Docker (`hashicorp/vault`, `postgres:18-alpine` — `src/test/java/.../support/IsolationContainers.java`).
  Vault is started in a static block, not as a bean, so `@DynamicPropertySource` can read its
  address before the context starts; Postgres uses `@ServiceConnection`.
- Tests only read `app.client_id` back; RLS enforcement itself is NOT tested here (that happens in
  the api module) — `ClientIsolationIntegrationTest`.

## Architecture & key flows
- `ClientScopedJpaTransactionManager.doBegin()` runs `select set_config('app.client_id', :clientId, true)`
  once, at transaction begin (`set_config` because `SET LOCAL` cannot take a bind parameter).
  Consequences:
  - `ClientContext.runAs` must wrap the transaction; calling it inside an already open (or nested
    `REQUIRED`) transaction does not change the setting.
  - Code outside a transaction of this manager (no `@Transactional`, raw JDBC) gets no setting →
    RLS returns nothing.
  - Without a context the value is `''`, not NULL — policies must use
    `nullif(current_setting('app.client_id', true), '')::uuid`.
- The manager replaces Boot's by bean name `transactionManager` + ordering before
  `org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration` (Boot 4 package);
  there is no `@ConditionalOnMissingBean`, so a consumer-defined transaction manager clashes
  (`config/ClientIsolationAutoConfiguration.java`).

## Conventions & invariants
- `ClientContext` is a plain (non-inheritable) `ThreadLocal`; `runAs` also sets/restores MDC `clientId`. Spring
  executors get context + MDC via the auto-configured `ClientContextTaskDecorator` (only if the service defines no
  other `TaskDecorator`); hand-made threads/executors need `ClientContext.wrap(task)` (`ClientContext.java`).
- The client id must come from an authenticated identity or verified event, never from request data.
- `ClientId.toString()` is the raw UUID; both the DB setting and the Vault key name
  (`<keyPrefix><uuid>`) depend on that format.
- Crypto beans exist only when `sieve.isolation.vault.uri` is set; then `token`, `transit-mount`,
  `key-prefix` are `@NotBlank` with no defaults — README values are examples
  (`config/ClientIsolationProperties.java`). Only token auth is built in; a custom `VaultOperations` bean wins.
- `messaging/ClientMessageExecutor` is auto-configured only when the service defines a `MailboxOwnership` bean
  (`@ConditionalOnBean`) and then also needs `AccessDeniedAudit` (startup fails without `sieve.isolation.audit.table`);
  it opens its own transaction, so call it outside any transaction. Idempotency is left to the consumer's handler.
  Its test runs as superuser with stand-in view/function, so RLS and grants are tested in api (`ApiReadViewTest`).
- `audit/AccessDeniedAudit` writes in `REQUIRES_NEW` (survives rollback, works under read-only tx; needs a 2nd pool
  connection) as `ClientContext.current()`; the table name is concatenated into SQL, hence the regex check. The
  service owns `<schema>.audit_event` (columns as api `V4__audit_event.sql`). Only foreign resources are audited:
  RLS hides them, so ownership needs a definer check (`MailboxOwnership.isOwnedByAnotherClient`).
- `ClientCrypto.encrypt/decrypt` take no client argument by design — the key always comes from the
  current context. `createClientKey` must run before the first `encrypt`; `destroyClientKey` sets
  `deletion_allowed` and deletes the key (irreversible crypto-shredding) — `ClientCrypto.java`.
