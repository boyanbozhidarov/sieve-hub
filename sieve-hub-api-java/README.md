# sieve-hub-api

The only public entry point of Sieve Hub. Minimal step-2 scope: clients (accounts), IMAP mailboxes
with encrypted app passwords, stateless JWT authentication and client isolation
(`PROJECT_PLAN.md` 2.10) via `sieve-hub-client-isolation`.

## Messages and read views
- Creating a mailbox publishes `MailboxConnected`, deleting one publishes `MailboxDisconnected`
  (DTOs in `sieve-hub-contracts`). Both are written to `api.outbox` in the same transaction as the
  change; `service/OutboxRelayService` publishes them to the topic exchange `sieve.api` (routing key =
  type) with publisher confirms and marks them as published. Delivery is at-least-once.
- api declares only its exchange; queues belong to the consumers.
- `api_read.v1_mailbox` gives mailbox-reader the mailbox settings and the still-encrypted secret
  (`db/migration/V3__api_read_views.sql`). Row-level security applies through the view.

## Endpoints
A mailbox is never created here: the client **connects** an existing mailbox at a provider so that
Sieve Hub can read it, and **disconnects** it to stop. Nothing is changed at the provider.

| Method | Path | Auth | Purpose | Notes |
|---|---|---|---|---|
| POST | `/api/auth/register` | – | Create a client account | Exists only with `SIEVE_REGISTRATION_ENABLED=true` (otherwise 404). Creates the client and its Vault key. |
| POST | `/api/auth/login` | – | Log in | Returns a Bearer JWT (`sub` = client id, HS256). Unknown user and wrong password give the same 401. |
| GET | `/api/clients/current` | Bearer | Get the current client | |
| POST | `/api/mailboxes` | Bearer | Connect a mailbox | IMAP with app password; the password is stored encrypted and never returned. Credentials are not checked yet. Publishes `MailboxConnected`. |
| GET | `/api/mailboxes` | Bearer | List connected mailboxes | |
| GET | `/api/mailboxes/{id}` | Bearer | Get one connected mailbox | Another client's mailbox gives the same 404 as a missing one. |
| DELETE | `/api/mailboxes/{id}` | Bearer | Disconnect a mailbox | Deletes its settings and app password; publishes `MailboxDisconnected`. Same 404 rule. |

## Isolation layers
1. The client comes only from the verified JWT subject (`security/ClientContextFilter`); request bodies have no client field.
2. Services filter every query by the current client id.
3. PostgreSQL row-level security (`FORCE`) on every client table; the app connects as `sieve_api_app`
   (no ownership, no `BYPASSRLS`). Login uses the `api.find_login` security-definer function.
4. Secrets are encrypted with the client's own Vault Transit key.

## Database roles
`src/main/docker/postgres-init/01-api-roles.sh` creates `sieve_api_migrator` (owns schemas `api` and
`api_read`, runs Flyway), `sieve_api_app`, `sieve_api_read_owner` (owns the read views, no login) and
`sieve_mailbox_reader_app` (SELECT on its views only). Mount it into `/docker-entrypoint-initdb.d/` of
the PostgreSQL container with `SIEVE_API_MIGRATOR_PASSWORD`, `SIEVE_API_APP_PASSWORD` and
`SIEVE_MAILBOX_READER_APP_PASSWORD` set; the root `docker-compose.yml` does this. The integration tests use the
same script.

## Configuration
| Env | Notes |
|---|---|
| `SIEVE_DB_URL` | default `jdbc:postgresql://localhost:5432/sievehub` |
| `SIEVE_API_APP_PASSWORD`, `SIEVE_API_MIGRATOR_PASSWORD` | role passwords |
| `SIEVE_JWT_SECRET` | base64, ≥ 32 bytes (`openssl rand -base64 48`) |
| `SIEVE_JWT_TTL` | default `1h`; no refresh tokens or revocation yet |
| `SIEVE_VAULT_URI`, `SIEVE_VAULT_TOKEN` | Vault with the transit engine enabled at `transit/` |
| `SIEVE_REGISTRATION_ENABLED` | default `false` |
| `SIEVE_MAILBOX_READER_APP_PASSWORD` | read by the PostgreSQL init script only |
| `SIEVE_RABBITMQ_HOST`, `SIEVE_RABBITMQ_PORT` | default `localhost`, `5672` |
| `SIEVE_RABBITMQ_USERNAME`, `SIEVE_RABBITMQ_PASSWORD` | default user `sieve-api`; the password has no default |
| `SIEVE_OUTBOX_POLL_INTERVAL` | default `1s` |

Health probes are public: `/actuator/health/liveness`, and `/actuator/health/readiness`, which is down while
PostgreSQL or RabbitMQ is unreachable. In Docker Compose the variable names in the root `.env` differ for the
RabbitMQ password and the Vault token (`SIEVE_API_RABBITMQ_PASSWORD`, `SIEVE_API_VAULT_TOKEN`); compose maps them.

## Build and test
Install the shared libraries first (contracts, then client-isolation: `mvn install` in each), then:
```bash
mvn verify   # Testcontainers: PostgreSQL 18, Vault 2.2, RabbitMQ 4 (Docker required)
```
`CrossClientAccessTest` and `RowLevelSecurityTest` are the cross-client access suite.
