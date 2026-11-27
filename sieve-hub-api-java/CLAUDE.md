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
- When a guide is added or removed, or its scope changes, update its row in the `## Subprojects`
  table of its nearest parent guide.

## Parent guide
Cross-cutting knowledge lives in [../CLAUDE.md](../CLAUDE.md). Depending on the host it may
already be in your context; if it is not, **read it before tasks that touch other subprojects or
shared contracts**. Do not inline or import it (e.g. Claude Code `@path`).

## Build, run & test
- `mvn verify` needs Docker: `AbstractApiIntegrationTest` starts `postgres:18-alpine` and Vault in a
  static block (shared by all test classes) and copies the real
  `src/main/docker/postgres-init/01-api-roles.sh` via a module-relative host path — run Maven from
  this module's directory.
- `RegistrationDisabledTest` overrides the registration flag via `@TestPropertySource` → separate
  Spring context (slower; keep such overrides rare).
- Runtime env vars without defaults: `SIEVE_API_APP_PASSWORD`, `SIEVE_API_MIGRATOR_PASSWORD`,
  `SIEVE_JWT_SECRET`, `SIEVE_VAULT_TOKEN` (`application.yml`). The JWT secret must base64-decode to
  ≥ 32 bytes or startup fails (`config/SecurityConfiguration.java`).
- Jackson 3 (`tools.jackson.*`, `JsonMapper`), not `com.fasterxml`.

## Architecture & key flows
- Request → `BearerTokenAuthenticationFilter` (HS256, issuer `sieve-hub-api`) → `ClientContextFilter`
  (added after it) wraps the chain in `ClientContext.runAs(ClientId.of(sub))` —
  `config/SecurityConfiguration.java`, `auth/ClientContextFilter.java`.
- Login is the only cross-client read: `auth/LoginLookupRepository.java` calls the `SECURITY DEFINER`
  function `api.find_login` via `JdbcClient`, because the RLS-protected `client` table is unreadable
  without a context. Unknown users are verified against a dummy Argon2 hash (timing), usernames are
  lowercased on register and login (`auth/LoginService.java`).
- Registration runs inside `runAs(newClientId)` (RLS only lets a client insert itself) and creates the
  Vault Transit key in the same transaction — a Vault failure rolls the row back; unique violation →
  409 (`auth/RegistrationService.java`).
- Disabled registration removes the controller (`@ConditionalOnBooleanProperty`) → 404, not 401/403
  (`auth/RegistrationController.java`, `common/GlobalExceptionHandler.java`).

## Conventions & invariants
- Two isolation layers: RLS **and** repository methods filtered by client id
  (`findByIdAndClientId`, … in `mailbox/MailboxRepository.java`). Never use plain `findById` for
  client data. A foreign row returns the same 404 body as a missing one (`CrossClientAccessTest`).
- The client id comes only from the JWT `sub`, never from a request body
  (`clientIdInRequestBodyIsIgnored`).
- Entities with app-assigned UUIDs must extend `common/NewAwareEntity.java`; otherwise Spring Data
  calls `merge` (extra SELECT) instead of `persist`.
- Every new migration (follow `db/migration/V1__clients_and_mailboxes.sql`): `ENABLE` + `FORCE` RLS,
  a `client_isolation` policy with both `USING` and `WITH CHECK`, `GRANT … TO ${app_role}` (Flyway
  placeholder from `application.yml`; tables are owned by the migrator, so no grant = no access),
  composite FK `(id, client_id)` for child tables. `ddl-auto: validate` → every entity change needs
  a migration.
- DB roles (`src/main/docker/postgres-init/01-api-roles.sh`): `sieve_api_migrator` owns schema `api`,
  runs Flyway, has `BYPASSRLS` only because `api.find_login` runs as it; `sieve_api_app` owns
  nothing, no `BYPASSRLS`. The schema is created by this script (`create-schemas: false`), not Flyway.
- `ClientCrypto` is used for mailbox secrets (`vault:v1:` ciphertext); deleting a mailbox does not
  touch Vault and nothing here calls `destroyClientKey` yet.

## Gotchas
- Raw JDBC in tests must run inside `transactionTemplate` within `ClientContext.runAs`, otherwise
  `app.client_id` is never set and RLS hides every row (`RowLevelSecurityTest`).
- README mentions mounting the init script into a Postgres container, but no compose file exists yet.
