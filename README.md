# Sieve Hub

Sieve Hub reads several mailboxes (read-only), uses AI to decide which emails are important, and gives
each one a category, a priority and a short reason. It is open source and self-hosted, and one
installation serves many clients whose mailboxes are fully isolated from each other.

The full design is in [PROJECT_PLAN.md](PROJECT_PLAN.md). Tickets and progress are on the public
[Sieve Hub board](https://boyanbozhidarov.youtrack.cloud/agiles/218-1/current) (YouTrack, read-only).

## Flow

![Sieve Hub end-to-end flow](docs/architecture-flow.svg)

The diagram shows the target architecture. Colours mark what is built today: green is implemented,
orange is partially implemented, dashed grey is a module that is still empty.
The purple band shows the client isolation layer, which runs inside every service (see
[Client isolation](#client-isolation)). The table under it shows which service uses PostgreSQL, Vault, Redis
and the shared libraries, and for what.

1. **User ↔ api.** The user registers, logs in (JWT) and manages mailboxes and settings over REST. Results
   of background work reach the browser over Server-Sent Events. Mailbox secrets are encrypted with the
   client's own Vault Transit key before they are stored.
2. **api → RabbitMQ.** api publishes events such as `MailboxConnected`, `MailboxDisconnected` and
   `ClientProfileChanged`, and commands such as `TestMailboxConnection` and `SendTestNotification`.
3. **Mail providers → mailbox-reader.** The mailbox-reader consumes `MailboxConnected` and fetches new mail through the
   Gmail API (`history.list`) or IMAP IDLE. It reads the encrypted credentials from api's read-only view.
4. **mailbox-reader → RabbitMQ.** Fetched mail is stored encrypted in PostgreSQL, and `MailStored` is published.
   Live mail and the 30-day backfill use separate queues.
5. **RabbitMQ → classifier.** The classifier consumes `MailStored`, checks that the mailbox belongs to the
   client, and reads and decrypts the mail through the mailbox-reader's read-only view.
6. **classifier ↔ LLM.** Deterministic rules run first. The remaining messages go to the model in batches
   that contain one client's mail only; the model may open full bodies through the read-only `read_body`
   tool and must answer with a schema-validated JSON verdict.
7. **classifier → RabbitMQ.** The verdict (category, priority, reason) is stored and `MailClassified` is
   published.
8. **RabbitMQ → notification.** Notification consumes `MailClassified` and acts on important mail.
9. **notification → user.** Notifications and digests go out through per-client channels (ntfy topic,
   Web Push).
10. **RabbitMQ → api.** api consumes `MailboxStatusChanged`, `MailClassified` and test results and pushes
    them to open browser sessions.

### Communication rules

- Services never call each other over HTTP. They exchange **commands and events through RabbitMQ** only,
  so any service can restart or scale without the others failing.
- Messages carry ids only (`clientId`, `mailboxId`, `messageId`), never mail content or secrets.
- Events are published through a **transactional outbox**; consumers are **idempotent** (at-least-once
  delivery), with retry queues and a dead-letter queue.
- A service reads another service's data only through that service's **versioned read-only views** in
  PostgreSQL. Writes never cross schemas.
- User actions that need an answer (for example testing a mailbox connection) return `202 Accepted`; the
  result arrives as an event and is pushed to the browser.
- Only api is exposed (in Kubernetes: the only Ingress). Workers scale on queue length.

### Client isolation

The shared [sieve-hub-client-isolation-java](sieve-hub-client-isolation-java/README.md) library is not a
separate service. It runs inside every service and works the same way in each of them:

1. **Client id.** It comes from an authenticated identity only: the JWT `sub` for HTTP requests, or the
   message's `clientId` after a check that the mailbox belongs to that client for consumers. It is never
   taken from request data.
2. **Context.** `ClientContext.runAs` binds the client to the current thread for the duration of the work.
3. **Database.** At the start of every transaction the library sets `app.client_id` in PostgreSQL. The
   row-level security policies (with `FORCE`) then return and accept only that client's rows. Without a
   context they return nothing.
4. **Encryption.** `ClientCrypto` encrypts and decrypts with the current client's own Vault Transit key.
   Deleting that key makes the client's data unreadable (crypto-shredding).

Details: [PROJECT_PLAN.md](PROJECT_PLAN.md), sections 1.10 and 2.10.

## Modules

| Module | Kind | Status |
|---|---|---|
| [sieve-hub-api-java](sieve-hub-api-java/README.md) | service | Implemented: JWT auth, clients, IMAP mailboxes; publishes `MailboxConnected`/`MailboxDisconnected` through a transactional outbox; read view `api_read.v1_mailbox` for mailbox-reader |
| [sieve-hub-classifier-java](sieve-hub-classifier-java/README.md) | service | Classification core implemented; no broker consumer yet |
| sieve-hub-mailbox-reader-java | service | Planned: reads mailboxes (Gmail API, IMAP), stores mail encrypted |
| sieve-hub-notification-java | service | Planned |
| [sieve-hub-client-isolation-java](sieve-hub-client-isolation-java/README.md) | shared library | Implemented: client context, RLS transactions, Vault crypto, per-message client context with mailbox-owner check for consumers |
| [sieve-hub-contracts-java](sieve-hub-contracts-java/README.md) | shared library | Partially implemented: the messages api publishes today; the others come with their producers |

Not set up yet: the consumers' queues (retry, dead-letter) and Redis. Docker Compose runs PostgreSQL, RabbitMQ,
Vault and api (see [Run locally](#run-locally)). Until a consumer has bound its queue, RabbitMQ drops the messages
api publishes.

## Build

There is no aggregator pom; every module builds on its own. The api depends on both shared libraries,
and client-isolation depends on contracts, so install them in this order:

```bash
(cd sieve-hub-contracts-java && mvn install)
(cd sieve-hub-client-isolation-java && mvn install)
(cd sieve-hub-api-java && mvn verify)
(cd sieve-hub-classifier-java && mvn verify)      # mvn verify -Pllm: real model, key in .env
```

The isolation and api tests need Docker (Testcontainers).

## Run locally

Docker Compose runs PostgreSQL 18, RabbitMQ 4, Vault and api. The classifier joins once it has a broker consumer.

```bash
cp .env.example .env          # fill in every empty value
docker compose up -d --build
docker compose ps             # api healthy, rabbitmq-init and vault-init exited (0)
```

| Service | Address (127.0.0.1 only) |
|---|---|
| api | http://127.0.0.1:8080 (readiness: `/actuator/health/readiness`) |
| PostgreSQL | 127.0.0.1:5432, database `sievehub` |
| RabbitMQ | AMQP 127.0.0.1:5672, management UI http://127.0.0.1:15672 (admin user from `.env`) |
| Vault | http://127.0.0.1:8200 |

The host ports can be changed in `.env` (`SIEVE_API_PORT`, `SIEVE_POSTGRES_PORT`, …). Every port is bound to
127.0.0.1, because Docker's own firewall rules bypass host firewalls such as ufw for published ports. This setup is
for local development only. Public HTTPS access comes with SH-43.

- **Files.** `docker-compose.yml` is environment-neutral: it has no published ports and no Vault server mode.
  `docker-compose.override.yml` adds the local settings and is loaded automatically. Stage and production will use
  one overlay, `docker-compose.prod.yml`, with `.env.stage` or `.env.prod` (SH-44).
- **Least privilege.** `rabbitmq-init` creates the RabbitMQ user `sieve-api`, which may only declare and publish to
  the `sieve.api` exchange. `vault-init` enables Transit and creates api's token `SIEVE_API_VAULT_TOKEN`, limited to
  the `transit/keys/client-*` keys. api never uses the RabbitMQ admin user or the Vault root token. Both init
  containers are safe to run again, and they run on every `docker compose up`.
- **Registration** is on in the local overlay (`SIEVE_REGISTRATION_ENABLED`, default `true` here, `false` elsewhere).
- **Database roles** are created by the init scripts only on the first start, with an empty volume. To start from
  scratch: `docker compose down -v`.

> **Warning: Vault runs in dev mode and keeps everything in memory.** A restart of the `vault` container loses every
> client's Transit key, which makes all stored mailbox secrets unreadable. After a restart, run
> `docker compose up -d --force-recreate vault-init api` to recreate the engine and api's token. Existing clients
> then have no key and must be registered again (or reset everything with `docker compose down -v`). Persistent
> Vault comes with SH-41.
