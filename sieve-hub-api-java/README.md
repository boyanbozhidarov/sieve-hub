# sieve-hub-api

The only public entry point of Sieve Hub. Minimal step-2 scope: clients (accounts), IMAP mailboxes
with encrypted app passwords, stateless JWT authentication and client isolation
(`PROJECT_PLAN.md` 2.10) via `sieve-hub-client-isolation`.

## Endpoints
| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/api/auth/register` | – | Exists only with `SIEVE_REGISTRATION_ENABLED=true` (otherwise 404). Creates the client and its Vault key. |
| POST | `/api/auth/login` | – | Returns a Bearer JWT (`sub` = client id, HS256). Unknown user and wrong password give the same 401. |
| GET | `/api/me` | Bearer | |
| POST/GET | `/api/mailboxes` | Bearer | IMAP with app password; the password is stored encrypted and never returned. |
| GET/DELETE | `/api/mailboxes/{id}` | Bearer | Another client's mailbox gives the same 404 as a missing one. |

## Isolation layers
1. The client comes only from the verified JWT subject (`auth/ClientContextFilter`); request bodies have no client field.
2. Services filter every query by the current client id.
3. PostgreSQL row-level security (`FORCE`) on every client table; the app connects as `sieve_api_app`
   (no ownership, no `BYPASSRLS`). Login uses the `api.find_login` security-definer function.
4. Secrets are encrypted with the client's own Vault Transit key.

## Database roles
`src/main/docker/postgres-init/01-api-roles.sh` creates `sieve_api_migrator` (owns schema `api`, runs
Flyway) and `sieve_api_app`. Mount it into `/docker-entrypoint-initdb.d/` of the PostgreSQL container
with `SIEVE_API_MIGRATOR_PASSWORD` and `SIEVE_API_APP_PASSWORD` set. The integration tests use the same script.

## Configuration
| Env | Notes |
|---|---|
| `SIEVE_DB_URL` | default `jdbc:postgresql://localhost:5432/sievehub` |
| `SIEVE_API_APP_PASSWORD`, `SIEVE_API_MIGRATOR_PASSWORD` | role passwords |
| `SIEVE_JWT_SECRET` | base64, ≥ 32 bytes (`openssl rand -base64 48`) |
| `SIEVE_JWT_TTL` | default `1h`; no refresh tokens or revocation yet |
| `SIEVE_VAULT_URI`, `SIEVE_VAULT_TOKEN` | Vault with the transit engine enabled at `transit/` |
| `SIEVE_REGISTRATION_ENABLED` | default `false` |

## Build and test
Install the isolation library first (`cd ../sieve-hub-client-isolation-java && mvn install`), then:
```bash
mvn verify   # Testcontainers: PostgreSQL 18 + Vault 2.2 (Docker required)
```
`CrossClientAccessTest` and `RowLevelSecurityTest` are the cross-client access suite.
