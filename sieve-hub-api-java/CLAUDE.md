# sieve-hub-api — Agent Guide

## Maintaining this document
This file is maintained by AI agents. Keep it up to date **automatically**, without being asked.
It covers the project in `sieve-hub-api-java/` and its subdirectories, except those that have their own guide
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
- `mvn verify` needs Docker: `AbstractApiIntegrationTest` starts `postgres:18-alpine`, Vault and RabbitMQ in a
  static block (shared by all test classes) and copies the real
  `src/main/docker/postgres-init/01-api-roles.sh` via a module-relative host path — run Maven from
  this module's directory.
- `RegistrationDisabledTest` overrides the registration flag via `@TestPropertySource` → separate
  Spring context (slower; keep such overrides rare).
- Runtime env vars without defaults: `SIEVE_API_APP_PASSWORD`, `SIEVE_API_MIGRATOR_PASSWORD`,
  `SIEVE_JWT_SECRET`, `SIEVE_VAULT_TOKEN` (`application.yml`). The JWT secret must base64-decode to
  ≥ 32 bytes or startup fails (`config/SecurityConfiguration.java`).
- Jackson 3 (`tools.jackson.*`, `JsonMapper`), not `com.fasterxml`.
- Readiness (`/actuator/health/readiness`, public via `/actuator/health/**` in `config/SecurityConfiguration.java`)
  includes `db` + `rabbit`; Hikari `connection-timeout` bounds the db check (`application.yml`). Compose healthcheck uses it.
- Boot 4.2: RabbitTemplate needs `spring-boot-starter-rabbitmq`; `-amqp` is only the AMQP 1.0 client (`pom.xml`).

## Architecture & key flows
- Request → `web/RequestIdFilter` (servlet filter, `HIGHEST_PRECEDENCE`, so 401s get a `requestId` too; clears the
  MDC at the end) → `BearerTokenAuthenticationFilter` (HS256, issuer `sieve-hub-api`) → `ClientContextFilter`
  (added after it) wraps the chain in `ClientContext.runAs(ClientId.of(sub))` —
  `config/SecurityConfiguration.java`, `security/ClientContextFilter.java`.
- Login is the only cross-client data read (besides the boolean `mailbox_owned_by_other_client`, below):
  `repository/LoginLookupRepository.java` calls the `SECURITY DEFINER`
  function `api.find_login` via `JdbcClient`, because the RLS-protected `client` table is unreadable
  without a context. Unknown users are verified against a dummy Argon2 hash (timing), usernames are
  lowercased on register and login (`service/LoginService.java`).
- Registration runs inside `runAs(newClientId)` (RLS only lets a client insert itself) and creates the
  Vault Transit key in the same transaction — a Vault failure rolls the row back; unique violation →
  409 (`service/RegistrationService.java`).
- Disabled registration removes the controller (`@ConditionalOnBooleanProperty`) → 404, not 401/403
  (`controller/RegistrationController.java`, `exception/GlobalExceptionHandler.java`).

## Conventions & invariants
- Two isolation layers: RLS **and** repository methods filtered by client id
  (`findByIdAndClientId`, … in `repository/MailboxRepository.java`). Never use plain `findById` for
  client data. A foreign row returns the same 404 body as a missing one (`CrossClientAccessTest`), but
  `MailboxService.findOwned` asks the definer function `mailbox_owned_by_other_client` (`V4__audit_event.sql`) and
  records foreign ones via isolation `AccessDeniedAudit` in `api.audit_event` (app role: INSERT/SELECT only).
- The client id comes only from the JWT `sub`, never from a request body
  (`clientIdInRequestBodyIsIgnored`).
- Entities with app-assigned UUIDs must extend `model/entity/NewAwareEntity.java`; otherwise Spring Data
  calls `merge` (extra SELECT) instead of `persist`.
- Every new migration (follow `db/migration/V1__clients_and_mailboxes.sql`): `ENABLE` + `FORCE` RLS,
  a `client_isolation` policy with both `USING` and `WITH CHECK`, `GRANT … TO ${app_role}` (Flyway
  placeholder from `application.yml`; tables are owned by the migrator, so no grant = no access),
  composite FK `(id, client_id)` for child tables. `ddl-auto: validate` → every entity change needs
  a migration.
- DB roles (`src/main/docker/postgres-init/01-api-roles.sh`): `sieve_api_migrator` owns schemas `api`/`api_read`,
  runs Flyway, has `BYPASSRLS` only for the definer functions; `sieve_api_app` owns nothing, no `BYPASSRLS`.
  Schemas are created by this script (`create-schemas: false`), not Flyway. Read views are owned by
  `sieve_api_read_owner` (no BYPASSRLS → RLS filters by the reader's `app.client_id`); readers get SELECT on views
  only (`V3__api_read_views.sql`). New reader role → init script + Flyway placeholder + grant on the view.
- Outbox: app role may only INSERT into `api.outbox`; the relay reads/marks via definer functions
  `outbox_claim` (FOR UPDATE SKIP LOCKED) / `outbox_mark_published` in one `TransactionTemplate`
  (`service/OutboxRelayService.java`). Enqueue via `OutboxService` inside the business tx (`MANDATORY`).
- `ClientCrypto` is used for mailbox secrets (`vault:v1:` ciphertext); deleting a mailbox does not
  touch Vault and nothing here calls `destroyClientKey` yet.

## Gotchas
- Log assertions: `support/LogCapture` (Logback list appender, sets `com.sievehub` to DEBUG); `OutputCaptureExtension`
  would miss MDC and key-values, which the plain test console pattern does not print.
- Raw JDBC in tests must run inside `transactionTemplate` within `ClientContext.runAs`, otherwise
  `app.client_id` is never set and RLS hides every row (`RowLevelSecurityTest`).
- AMQP tests (`MailboxEventsTest`): the relay runs on schedule in every test context, so a bound queue also gets
  other tests' messages — filter by mailbox id. `AnonymousQueue` (auto-delete) vanishes after the first
  `receive(timeout)`; RabbitMQ 4 rejects transient non-exclusive queues → use a durable queue and delete it.
