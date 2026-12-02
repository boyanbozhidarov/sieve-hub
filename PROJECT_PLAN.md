# Sieve Hub: Project Plan

Sieve Hub reads several mailboxes (read-only), uses AI to decide which emails are important, and gives each one a category, a priority and a short reason. Users see the result in a web UI and get notifications and digests. It is a professional rebuild of the `mail-watch` prototype, written in Java with LangChain4j.

Sieve Hub is **open source and self-hosted**: anyone with a personal server can start it with Docker Compose. Each installation connects Gmail through its own OAuth client, with no waiting for Google verification (see 2.9).

One installation serves **many clients at the same time**. A client is one user account with its own set of mailboxes. The mailboxes of one client are **fully isolated** from those of every other client: even if an attacker takes over one client's account, they cannot reach another client's mailboxes or data (see 2.10).

---

## 1. Technologies

### 1.1 Core

| Area | Technology | Notes |
|---|---|---|
| Language | **Java 21** | Virtual threads let thousands of long-lived IMAP IDLE connections run cheaply, without reactive code. |
| Framework | **Spring Boot** (microservices) | Four services (api, mailbox-reader, classifier, notification) and two shared libraries. See 1.9. |
| Build | Maven or Gradle | *Open decision.* |

### 1.2 AI / LLM

| Area | Technology | Notes |
|---|---|---|
| LLM framework | **LangChain4j 1.x** | The Java counterpart of LangChain. It is a separate project, not an official port. |
| Classification | LangChain4j **AI Services** | A typed interface such as `EmailClassifier.classify(email)` returns `Importance`, `Category` and `Reason`. Structured output is enforced with a JSON schema. |
| Input/output validation | LangChain4j **Guardrails** | Filters and validates what goes into the model and what comes out. Part of the prompt-injection defense. |
| On-demand body reading | LangChain4j `@Tool` (`readBody`) | The model gets only headers and a snippet, and opens the full body only when it needs it (as `mail-watch` does). The tool is read-only. |
| Models | Cloud LLM: **Alibaba Cloud Model Studio** (DashScope, OpenAI-compatible API), `qwen3.8-flash` | One unified API, so models can be swapped without code changes. A local model is not planned for now. |
| Embeddings | LangChain4j embedding models | Used for the semantic cache. |
| Vector store | **Redis** vector store (PGVector as an alternative) | Supports the semantic cache. |

### 1.3 Mail access

| Provider | Technology | Phase |
|---|---|---|
| Gmail | **Google API Java Client** (Gmail API) + OAuth2 (`gmail.readonly`) through the installation's own OAuth client (2.9). New mail is detected by polling `history.list`. | MVP |
| Gmail push | Google Cloud Pub/Sub (optional, needs extra setup) | Phase 3 |
| Generic IMAP | **Angus Mail** (successor of Jakarta Mail), IMAP IDLE, app passwords | MVP |
| Outlook / Microsoft 365 | **Microsoft Graph** with delegated `Mail.Read` (multi-tenant app) | Later phase |

### 1.4 Infrastructure

| Area | Technology | Notes |
|---|---|---|
| Message broker | **RabbitMQ** (Spring AMQP), quorum queues | The only channel between services: commands and events, with retry queues and a dead-letter queue. Messages carry ids only, never mail content or secrets (see 1.10 and 2.10). |
| Database | **PostgreSQL** | Row-level security for client isolation (2.10). Migrations with Flyway or Liquibase. |
| Cache | **Redis** (Spring Data Redis) | Classification cache, semantic cache, rate-limit counters. |
| Distributed locks | **Redisson** | Deduplication, so two workers never process the same message. |
| Resilience | **Resilience4j** | Circuit breaker, retry with exponential backoff, rate limiter, bulkhead. |
| Secrets | **Spring Vault** (HashiCorp Vault) or a cloud KMS | Envelope encryption with a data key per client, for tokens, passwords and stored mail content. *Open decision.* |
| Deployment | **Docker**, Docker Compose | Kubernetes is optional, for horizontal scaling. |

### 1.5 Security

| Area | Technology |
|---|---|
| Authentication and OAuth | **Spring Security** + **Spring Security OAuth2 Client** (Authorization Code + PKCE) |
| Secret storage | Vault / KMS (see 1.4) |

### 1.6 Observability

| Area | Technology |
|---|---|
| Metrics | **Micrometer** + **Prometheus**, dashboards in **Grafana** |
| Tracing | **OpenTelemetry** |
| LLM tracing | **Langfuse** (through OpenTelemetry) |

### 1.7 Testing

| Area | Technology |
|---|---|
| Unit tests | **JUnit 5**, Mockito |
| Integration tests | **Testcontainers** (PostgreSQL, Redis, the broker) |
| Load tests | **k6** |
| Security tests | A prompt-injection test suite (a corpus of attacking emails) and a cross-client access test suite (2.10) |

### 1.8 Clients and notifications

| Area | Technology |
|---|---|
| Web UI | **Angular**, continuing the `mail-watch` client |
| Push | **ntfy** and/or Web Push. More channels (e.g. Telegram, email digest) later. |

### 1.9 Services and shared libraries

All Java code lives in `sieve-hub/`. Every directory with Java code ends in `-java`.

```
sieve-hub/
├── sieve-hub-api-java/                  service
├── sieve-hub-mailbox-reader-java/       service
├── sieve-hub-classifier-java/           service
├── sieve-hub-notification-java/         service
├── sieve-hub-contracts-java/            shared library
└── sieve-hub-client-isolation-java/     shared library
```

**Services**

| Service | Responsibilities |
|---|---|
| **api** (core / BFF) | The only public entry point. Spring Security, OAuth2 + PKCE flow, setup wizard, clients, mailboxes, criteria and handles, feedback → learned rules, GDPR export/delete, disconnect/revoke, audit log, REST for the Angular UI. |
| **mailbox-reader** | `MailSource` SPI (Gmail API polling, IMAP IDLE, later Graph), checkpoints (`historyId`, `UIDVALIDITY`/`UID`), backfill, `MailboxAssignmentStrategy`. Stores fetched mail encrypted and publishes events to the broker. |
| **classifier** | LangChain4j AI Services, guardrails, `readBody` tool, model cascade (rules → cloud LLM), template/semantic cache, PII masking, circuit breaker, DLQ. |
| **notification** | Consumes `MailClassified` events and acts on important mail, ntfy/Web Push, scheduled digests (ShedLock), retention pruning. |

**Shared libraries**

| Library | Contents |
|---|---|
| **contracts** | Event DTOs exchanged through the broker. No business logic. |
| **client-isolation** | Everything needed to enforce client isolation (2.10) the same way in every service: `ClientContext` and its propagation (HTTP → event → consumer → transaction), `SET LOCAL app.client_id` for every transaction, encryption and decryption with the client's key, client-scoped Redis and cache keys, and the check that a `mailboxId` belongs to the `clientId` of an event. |

The isolation rules are implemented once, in the shared library, and not separately in each service. A gap in one service would otherwise open a path to other clients' data.

**Data ownership**
- One PostgreSQL instance. Each service owns its own schema and writes only to it.
- Other services learn about changes through messages and read another service's data only through its published read-only views (see 1.10).

**Not separate services**
- Rules engine, caches, feedback, audit, retention, Sieve export and the setup wizard are modules inside the services above.
- There is no separate auth service (e.g. Keycloak). Spring Security in `api` is enough for a self-hosted installation.
- There is no custom key service. Vault Transit (or the KMS equivalent) does encryption and decryption (see 2.10).

### 1.10 Service communication

> **Decision.**
> - Services **never call each other synchronously**. There is no service-to-service HTTP.
> - They communicate only through **RabbitMQ**: commands and events.
> - They read another service's data only through that service's **published read-only views** in PostgreSQL.
> - Only `api` is reachable from outside (in Kubernetes: the only Ingress).

**Why**
- Any service can be down, restarted, rolled out or scaled (Kubernetes) without the others failing. Messages wait in their queues.
- No service discovery, no internal authentication between services, no cascading timeouts, no service mesh needed.
- Load peaks are absorbed by queues instead of being passed on.

**Messages**
- **Events** say that something happened. The producer does not know who consumes them.
- **Commands** ask exactly one service to do something. The answer, if any, is a separate event.
- Every message has a `messageId` (idempotency key), `clientId`, `occurredAt`, a type and a schema version. Mail-related messages also carry `mailboxId` and the message id.
- Messages carry **ids only**, never mail content, OAuth tokens or passwords. Their DTOs live in `contracts`.

| Message | Kind | Producer → consumers | Purpose |
|---|---|---|---|
| `MailboxConnected` | event | api → mailbox-reader | Start reading the mailbox. |
| `MailboxDisconnected` | event | api → mailbox-reader, classifier, notification | Stop reading, delete the mailbox's data in every schema. |
| `ClientDeleted` | event | api → all services | GDPR delete of all client data. |
| `ClientProfileChanged` | event | api → classifier | Refresh cached criteria, handles and learned rules. |
| `NotificationSettingsChanged` | event | api → notification | Refresh cached channels and digest schedule. |
| `TestMailboxConnection` | command | api → mailbox-reader | Check new or changed credentials. |
| `MailboxStatusChanged` | event | mailbox-reader → api | Connection test result, expired or revoked credentials ("Reconnect mailbox"). |
| `MailStored` | event | mailbox-reader → classifier | A fetched message is stored and ready to classify. |
| `MailClassified` | event | classifier → notification, api | Verdict stored; notification acts on important mail, api updates open UIs. |
| `SendTestNotification` | command | api → notification | Send a test message to the client's channel. |
| `TestNotificationSent` | event | notification → api | Result of the test notification. |

**Interactive actions are asynchronous too**
- When the user waits for an answer (test a mailbox connection, send a test notification), `api` publishes a command and returns `202 Accepted` with a request id.
- The result arrives as an event. `api` stores it and pushes it to the browser over **Server-Sent Events** (polling as a fallback). If no answer arrives within a timeout, the UI shows that the check is still pending.
- With several `api` replicas, the browser's SSE connection may be held by another pod than the one that consumes the event. Every `api` instance therefore has its own exclusive, auto-delete queue for UI updates, bound to the same events, and pushes only to its own connections.

**RabbitMQ topology**
- One topic exchange per producing service (`sieve.api`, `sieve.mailbox-reader`, `sieve.classifier`, `sieve.notification`). The routing key is the message type.
- Every consuming service owns its durable **quorum queues** (replicated, safe when a broker node or pod restarts) and binds them to the routing keys it needs. All replicas of a service consume from the same queue (*competing consumers*).
- **Retry:** failed messages go to delayed retry queues with exponential backoff, then to a **dead-letter queue** per queue. A poison message never blocks the queue.
- **Backpressure:** the classifier's prefetch limit equals the number of LLM calls one instance may run at the same time.
- **Live mail before backfill:** backfill (the first 30 days) and live mail use separate queues, so a large backfill never delays new mail.

**Reliable publishing and consuming**
- **Transactional outbox.** A message is written to an `outbox` table in the same transaction as the data change. A relay publishes it with publisher confirms and marks it as sent. Code never publishes directly inside a database transaction, so a pod killed between commit and publish loses nothing. Several relay instances are safe (`FOR UPDATE SKIP LOCKED`).
- **At-least-once delivery, idempotent consumers.** A consumer records the `messageId` in its schema in the same transaction as the effect, and skips messages it has already processed.
- **No ordering guarantee.** Consumers must tolerate reordering, for example `MailStored` for a mailbox that was disconnected in the meantime is dropped.
- **Client context.** A consumer runs every message inside `ClientContext.runAs(clientId)` and first checks that the mailbox belongs to that client (see 2.10). This lives in `client-isolation`.

**Reading another service's data**
- The owning service publishes **versioned read-only views** in a separate schema, for example `api_read.v1_mailbox`, `mailbox_reader_read.v1_message`, `classifier_read.v1_verdict`. Only these views are a contract; tables stay private and can change freely.
- A breaking change creates a new view version (`v2_…`). The old one stays until every reader has moved.
- A reader's database role has `SELECT` on the listed views only, never on tables. The views are owned by a role without `BYPASSRLS` (for api: `sieve_api_read_owner`), so the tables' row-level security still filters by the `app.client_id` the reader sets for its transaction. (`security_invoker` views are not used: they would require `SELECT` on the tables for every reader.) Encrypted columns stay encrypted; a reader decrypts with the client's key only where 2.10 allows it.
- Writes never cross schemas.

| Reader | Reads views of | Data |
|---|---|---|
| mailbox-reader | api | Mailbox settings and encrypted credentials. |
| classifier | api | Criteria, handles and learned rules. |
| classifier | mailbox-reader | Stored mail (encrypted). |
| notification | api | Channels and digest schedule. |
| notification | mailbox-reader, classifier | Subject, category and reason for notifications and digests. |
| api | mailbox-reader, classifier | Mail and verdicts for the UI and for feedback. |

- *Trade-off:* all services share one PostgreSQL cluster. It scales with a larger instance and read replicas. Splitting it into several databases later means replacing views with event-fed copies; the view contract keeps that change local to the readers.

**Kubernetes readiness**
- Only `api` has an Ingress. Network policies allow each service to reach only PostgreSQL, RabbitMQ, Redis and Vault, plus its own external systems (mailbox-reader → mail providers, classifier → LLM, notification → push channels).
- Each service has its own credentials: database role, RabbitMQ user limited to its exchanges and queues, and Vault policy.
- **Autoscaling:** classifier and notification scale on queue length (KEDA). `api` scales on CPU or request rate (HPA). `mailbox-reader` scales by number of mailboxes, spread across instances by `MailboxAssignmentStrategy` (see 2.3).
- **Probes and shutdown:** readiness is false until the database and the broker are reachable. On shutdown a service stops consuming, finishes or requeues in-flight messages within the grace period, and mailbox-reader hands its mailboxes back for reassignment.

---

## 2. Requirements

### 2.1 Functional

**Mailbox connection**
- Gmail is connected with one click ("Sign in with Google"). Users never register an OAuth app. The administrator of the installation creates one OAuth client once, guided by the setup wizard (see 2.9).
- Generic IMAP accounts are connected with an app password. This is meant for non-Gmail providers and advanced users.
- A "Disconnect mailbox" action revokes the token at the provider and deletes all data stored for that mailbox.
- Every provider sits behind one `MailSource` SPI with normalized folder roles (`inbox`, `archive`, `sent`, `drafts`, `trash`, `spam`, `ads`, `other`). This continues the `mail-watch` mail-source contract.

**Classification**
- Each email gets:
  - a **priority level** (instead of the prototype's yes/no flag);
  - a **category**: Correspondence, Finance, Institutions & Contracts, Security & Accounts, Orders & Deliveries, System Alerts, or Not important;
  - a one-sentence **reason**.
- These domain rules come from the prototype's `criteria.md`:
  - The sender alone never decides importance.
  - Order and parcel status updates are always important.
  - Automated reports are important only when something failed. A repeated failure is still a failure.
  - Work-tool notifications (ClickUp, GitHub, GitLab, Jira) are important only when the user is mentioned or assigned. Detection uses the user's configured handles.
  - CI failures are important only for the user's own work or the main branch.
- The classifier is aware of conversations: a new message in a thread that is already important gets a hint, and the user's own replies are skipped.
- Spam and promotions folders are classified as well, so important mail that landed there is not missed.
- Messages are sent to the LLM in batches, with schema validation and one corrective retry when the output is malformed.

**User features**
- On first connection, the last 30 days are backfilled without notifications.
- Notifications fire for important mail. Digests are sent on a configurable schedule.
- Feedback loop: the user can correct a verdict, and corrections become per-sender or per-pattern rules that apply before the LLM.
- Many clients use one installation at the same time. Each client manages their own mailboxes, criteria and handles in a settings UI (no hand-edited config files). Mailboxes are never shared between clients (see 2.10).
- Starred items are excluded from retention pruning.
- *Optional:* learned rules can be exported as **Sieve scripts (RFC 5228)**, which also justifies the name.

### 2.2 Security

**OAuth and credentials**
- The OAuth flow is **Authorization Code + PKCE** with a `state` parameter against CSRF. No implicit flow.
- **Least privilege.** Gmail uses only `gmail.readonly` and Microsoft uses only `Mail.Read`. The system never sends, modifies, moves or deletes mail.
- **Envelope encryption** protects refresh tokens and IMAP passwords. Each user has a data key, and the master key lives in Vault or KMS.
- Tokens and passwords never appear in logs and never reach the LLM.
- Revocation is real: disconnecting a mailbox revokes the token at Google or Microsoft and deletes the data. CASA would require this too, so the design stays ready for verification if it is ever needed.

**Prompt-injection defense**

Anyone can send the user an email with hidden instructions, so:
- Email content is always treated as **data, never as instructions**. It is placed in clearly delimited sections of the prompt.
- Model output must match a **strict JSON schema**. Anything else is rejected.
- **Guardrails** validate input and output.
- The model has **no tools with side effects**. It can only read the body of the message being classified.

**Isolation and privacy**
- Clients are strictly isolated from each other, using authorization checks, PostgreSQL **row-level security** and per-client encryption (see 2.10).
- **PII is masked** before content goes to a cloud LLM.

**Auditing and standards**
- An **audit log** records every access to a mailbox.
- The security design follows **OWASP ASVS** from the start. CASA is based on it, and this is also a strong point for the portfolio.

### 2.3 Scalability

> **Status: deferred.** The first versions do **not** implement scalability. Each service runs as **a single instance**. Every implementation step must still keep scalability possible, so that it can be added in a later phase without rewriting core code (see *Design rules for the first versions* below).

**Target architecture (later phase)**
- Services are separated so each one scales on its own:
  - **mailbox-reader:** IMAP IDLE connections and Gmail push notifications.
  - **Classifier:** LangChain4j workers.
  - **Notification:** notifications and digests.
  - **API:** the public entry point.
- A **message queue** sits between mailbox-reader and classifier. It absorbs bursts (for example, 500 emails arriving at once in the morning), and classifier workers scale horizontally.
- Thousands of long-lived IMAP connections are spread across mailbox-reader instances with **consistent hashing**.
- Services scale automatically, for example on Kubernetes.

**First versions (MVP and Phase 2)**
- The services and the message broker exist from the start, with **one instance per service**.
- Not implemented yet:
  - running several instances of a service;
  - sharding mailboxes across mailbox-reader instances;
  - autoscaling.

**Design rules for the first versions**

Every implementation must follow these rules, so that scaling later is a matter of adding instances and configuration:
- **Stateless services.** Durable state lives in PostgreSQL or Redis, never only in process memory. A service instance can be restarted or replaced at any time.
- **Communication only through the broker** (see 1.10), never through direct calls between services. Consumers follow the *competing consumers* pattern, so a second instance can join without code changes.
- **Idempotent processing** keyed by the message id (see 2.4). Processing the same message twice must be safe.
- **Distributed locks, not local ones.** Deduplication and other mutual exclusion go through Redis (Redisson), never through `synchronized` or in-memory sets.
- **Mailbox assignment behind an abstraction.** Use an interface such as `MailboxAssignmentStrategy`. The first version assigns every mailbox to the single mailbox-reader instance. Consistent hashing replaces it later.
- **Scheduled jobs are safe with several instances.** Digests, pruning and similar jobs use a distributed lock (e.g. ShedLock), so only one instance runs each job.
- **Configuration through the environment.** No instance-specific values in code. Every service runs the same way in Docker Compose and Kubernetes.
- **No server-side HTTP sessions** pinned to one instance. API authentication is stateless (e.g. tokens) or keeps sessions in Redis.

### 2.4 Reliability

**Processing guarantees**
- **Idempotency.** Every message has a stable key (`Message-ID` / provider id), so processing it again never creates duplicates.
- **Precise checkpoints:**
  - IMAP: `UIDVALIDITY` + `UID`.
  - Gmail: `historyId`.
  - After a restart the system continues from the last processed message and never skips any. This replaces the prototype's date-based checkpoint and its 500-row limit.
- **Retry with exponential backoff**, plus a **dead-letter queue** for messages that keep failing.
- Messages that are not yet classified stay pending and are retried. They are never lost.

**Failure handling**
- A **circuit breaker** guards the LLM provider. When the provider is down or rate-limited, the system falls back to rules and keeps running; messages without a verdict stay pending.
- Each source can fail on its own: an error on one mailbox does not stop the others.

**Operations**
- Every service has **health checks** and **graceful shutdown**.

### 2.5 Performance, LLM cost and caching (Redis)

**LLM load** (part of the MVP)
- A **model cascade** keeps large-LLM calls to a minimum, which saves money from the first version:
  1. Deterministic rules and learned user rules.
  2. The cloud LLM only for messages the rules do not decide.
- Messages are batched for the LLM. Batch size depends on the model (models miss rows in long lists).

**Caches**
- **Template cache.** Emails from the same sender with the same template (for example, recurring job reports) are classified once. Later ones come from the cache.
- **Semantic cache.** Almost identical emails (for example, "PR #192 merged" and "PR #193 merged") are matched by embedding similarity.
- Both caches are **scoped per client**. A cache hit never crosses a client boundary (see 2.10).

**Limits and deduplication**
- **Rate limiting and quotas** for the Gmail API and the LLM providers.
- **Deduplication.** A Redis lock (Redisson) keeps two workers from processing the same message.

### 2.6 Observability and cost

- Metrics, distributed traces and structured logs cover every service.
- Every LLM call records its tokens, cost, latency and model.
- Dashboards show:
  - latency (end-to-end and per stage);
  - queue depth;
  - **cache hit rate**, meaning how many LLM calls were saved;
  - **cost per 1,000 emails**.
- Alerts fire on repeated classification failures, expired provider credentials and a growing dead-letter queue.

### 2.7 Privacy and compliance

**Data handling**
- There is a configurable data retention policy, with starred mail exempt.
- GDPR: users can export and delete all of their data.
- Internationalization: categories and reasons are not hard-coded in one language.

**Google verification and CASA**
- Gmail read scopes are *restricted*. Normally they require Google verification plus an annual **CASA** assessment.
- The self-hosted model (see 2.9) avoids both, because every installation is its own small, unverified app.

### 2.8 Testability and demo

**Tests**
- Integration tests use **Testcontainers** with a real PostgreSQL, Redis and broker.
- The **prompt-injection suite** checks that attacking emails are classified as data and never cause actions.
- The **cross-client access suite** checks that client A can never read or change client B's data (see 2.10).

**Demo**
- A **k6 load test** sends 10,000 emails and produces charts for latency, cache hit rate and cost per 1,000 emails.
- An attacking email is shown being refused.
- The demo states concrete figures, for example "the cache cut LLM costs by X%".

### 2.9 Self-hosting and Google authorization

> **Decision.**
> - Sieve Hub is distributed as open source and run with Docker Compose on the administrator's own server.
> - Each installation uses **its own Google OAuth client**, published in **"In production"** mode **without Google verification**.
> - Nobody waits for approval from Google.
>
> This keeps sign-in easy for the users of an installation, avoids verification for administrators, and keeps OAuth-level security.

**Why this model**
- Creating an OAuth client in Google Cloud Console is free, needs no approval from Google, and takes about 10 minutes once per installation.
- An installation serves a few people (the administrator, family, a small team), so it stays under the 100-user cap for unverified apps. Verification and CASA are not needed.
- Mail data stays on the administrator's server. The project authors process nobody's mail, so they are not the app's publisher toward Google.
- Security stays at OAuth level:
  - the access scope is limited to `gmail.readonly`;
  - tokens can be revoked;
  - no passwords are stored.

**Rules**
- **No shared OAuth client is ever shipped** in the Docker image or the repository. With a shared client:
  - the project authors would become the publisher for every installation;
  - all installations would share one 100-user cap;
  - going past that cap would require verification and an annual CASA assessment;
  - the client secret would be public in the open source code.
- The client ID and secret are provided through `.env` or Docker secrets and are never built into the image.
- The administrator **must publish the app** (Testing → In production). In Testing mode, tokens expire 7 days after consent, and every user has to sign in again each week. This is the most common reason self-hosted tools "stop working".
- On first sign-in, users see the "Google hasn't verified this app" screen once and click *Advanced → Continue*. The README explains this with screenshots, so nobody is alarmed.
- **Google Workspace option.** Administrators with their own Workspace domain can choose user type **Internal**. Users in that domain then see no warning, there is no user cap, and tokens do not expire.

**Setup wizard (first start)**

The wizard guides the administrator step by step:
1. Create a Google Cloud project.
2. Enable the Gmail API.
3. Configure the OAuth consent screen (External or Internal) with the single scope `gmail.readonly`.
4. Create an OAuth client of type "Web application". The wizard shows the exact redirect URI, ready to copy.
5. Enter the client ID and secret, or set them in `.env`.
6. Publish the app ("In production").
7. Run a test sign-in.

**Constraints the documentation must cover**
- **Redirect URI.** Google accepts only HTTPS redirect URIs on a public domain. Plain HTTP is allowed only for `localhost`, and raw IP addresses and private host names (e.g. `.local`) are rejected. Two setups are supported:
  - a domain with a TLS reverse proxy;
  - connecting mailboxes through `http://localhost`, for example over an SSH tunnel.
- **Gmail API, not IMAP, for Gmail.** `gmail.readonly` works with the Gmail API only. IMAP with OAuth (XOAUTH2) would require the full-access scope `https://mail.google.com/`.
- **Detecting new mail:**
  - By default, Sieve Hub polls `users.history.list` from the stored `historyId`. This needs no extra setup.
  - Push through Google Cloud Pub/Sub is optional. It requires a Pub/Sub topic, which means extra wizard steps. A pull subscription works without a public endpoint.
- **Health check.** When a token has expired or been revoked, the UI says exactly what to do ("Reconnect mailbox").
  - If refresh fails with `invalid_grant` about 7 days after consent, the message explains that the app is probably still in Testing mode.

**Fallback: app password + IMAP**
- This path is for users who don't want to set up OAuth, and for mailboxes outside Gmail.
- It is quicker to set up (no Google Cloud Console) but less secure:
  - it gives full access to the mailbox;
  - the secret is equivalent to a password;
  - Google may disable app passwords in the future.
- It is documented as a fallback only. App passwords are encrypted the same way as OAuth tokens.

**Possible later direction: hosted SaaS**
- For now, Sieve Hub stays self-hosted: many clients per installation, each installation with its own OAuth client.
- Later, the project may move to a **hosted SaaS**, a central service for many clients. That move requires:
  - rewriting this section (2.9): a shared OAuth client, Google verification and an annual CASA assessment;
  - bringing scalability (2.3, Phase 4) forward.
- Client isolation (2.10) is designed so that it already holds in a hosted setting and does not need to be rebuilt for that move.

### 2.10 Client isolation

> **Decision.**
> - A **client** is one user account. Every mailbox belongs to exactly one client and is never shared.
> - Isolation is **cryptographic + row-level security**: one shared PostgreSQL database with RLS, and a separate data key for each client.
> - **Threat model:** an attacker fully controls client A's account (stolen password or session). They must still have no way to read, list, change or disconnect any mailbox or data of client B.

**Identity and authorization**
- The current client is taken **only from the authenticated identity**, never from request parameters, paths or message bodies.
- Every access to a mailbox, message, classification, rule or setting checks that it belongs to the current client. Requests for another client's resources get the same "not found" answer as resources that do not exist, so they reveal nothing.
- Resource ids are random UUIDs. This is defense in depth only, never the main protection.
- The installation administrator configures the installation (OAuth client, setup wizard), but has **no access through the application** to other clients' mailboxes, messages or classifications.

**Database**
- Every table with client data has a `client_id` column and a PostgreSQL **row-level security** policy on it, with `FORCE ROW LEVEL SECURITY`.
- Each service sets the client for every transaction (for example `SET LOCAL app.client_id`), so a query without client context returns nothing.
- The application connects with a database role that does not own the tables and has no `BYPASSRLS`. Migrations run with a separate role.

**Encryption**
- Each client has its own **data key** (envelope encryption, master key in Vault/KMS, see 1.4).
- The data key protects the client's OAuth tokens, IMAP passwords and stored mail content (subjects, snippets, bodies, reasons).
- A data key is only unwrapped for work on that client's data. Even a leak at SQL level returns only ciphertext of other clients.
- Encryption and decryption go through **Vault Transit** (or the KMS equivalent), so keys never leave the secret store. There is no custom key service.
- Only the services that need plaintext may decrypt:

| Service | Decrypts |
|---|---|
| api | Mail content shown in the UI; tokens for revocation. |
| mailbox-reader | OAuth tokens and IMAP passwords, to read mail from the provider. |
| classifier | Mail content passed to the LLM. |
| notification | Only what notifications and digests show (subject, category, reason). |

**Messaging and processing**
- **Events carry ids only, never mail content.** `mailbox-reader` stores fetched mail encrypted in PostgreSQL. The event says which message is ready, and `classifier` reads the encrypted content from the database and decrypts it with the client's key.
  - The broker and the dead-letter queue therefore hold no personal data, and clients' mail is never mixed in one place.
  - Events stay small.
- Every message carries `clientId`; mail-related messages also carry `mailboxId` and the message id (see 1.10). Consumers check that the mailbox belongs to that client before they process anything.
- **LLM batches contain messages of a single client only.** An attacking email could otherwise make the model repeat another client's mail in its output.
- The `readBody` tool can only read messages from the batch being classified, so never another client's mail.
- Learned rules, criteria and handles are per client and are only applied to that client's mail.

**Caches and storage outside PostgreSQL**
- Redis keys, locks and rate-limit counters carry the client id.
- The template and semantic caches are scoped per client. Vector search is always filtered by client.
- Notification channels are per client (for example, a secret ntfy topic per client), so notifications and digests reach only their owner.

**Observability and audit**
- Logs, traces and LLM traces (Langfuse) contain no mail content and no secrets, only ids.
- The audit log records every denied attempt to reach another client's data. Repeated attempts raise an alert.

**Limits**
- This design protects clients from each other inside the application. It does **not** protect against full compromise of the server itself (root access to the host, or the Vault/KMS master key). That risk belongs to the administrator of the installation and is stated in the documentation.

---

## 3. MVP Scope and Phases

| Phase | Scope |
|---|---|
| **Phase 1 (MVP)** | Docker Compose deployment, setup wizard for the installation's own Google OAuth client (2.9), Gmail (OAuth + Gmail API), generic IMAP (app passwords), classifier with rules → cloud LLM cascade, structured output and guardrails, PostgreSQL + Redis, the queue, the web UI, notifications, backfill, full client isolation (2.10). Services run as a single instance each, built according to the scalability design rules (2.3). |
| **Phase 2** | Outlook / Microsoft 365 (Graph), feedback loop with learned rules, semantic cache, digests, more notification channels. |
| **Phase 3** | Sieve script export, optional Gmail push through Pub/Sub. |
| **Phase 4 (Scalability)** | Several instances per service, mailbox sharding with consistent hashing, autoscaling and Kubernetes deployment, load tests with k6 (10,000 emails). |
| **Possible later: hosted SaaS** | Central service for many clients: shared OAuth client, Google verification and CASA (see 2.9). |

---

## 4. Open Decisions

- Build tool: Maven or Gradle.
- ~~Cloud LLM provider and model.~~ Decided: Alibaba Cloud Model Studio (DashScope), `qwen3.8-flash`.
- Secret store: HashiCorp Vault or a cloud KMS.
- Notification channels beyond ntfy and Web Push.

---

## 5. Lessons from the `mail-watch` Prototype

| Prototype weakness | Sieve Hub approach |
|---|---|
| Gmail is read by scraping the web UI with Playwright and a Chrome profile, which is slow and fragile. | Gmail API with OAuth2 (`gmail.readonly`), through the installation's own OAuth client. |
| Every email costs an LLM call. | Rules before the cloud LLM, plus template and semantic caches. |
| No way to correct verdicts. | Feedback loop with learned per-sender and per-pattern rules. |
| Importance is a yes/no flag. | Priority levels plus digests. |
| Single user, configured through hand-edited TOML and Markdown. | Multi-tenant, with a settings UI. |
| SQLite storage. | PostgreSQL with row-level security. |
| Date-based checkpoints with a 500-row list cap. | IMAP `UIDVALIDITY`/`UID` and Gmail `historyId` checkpoints. |
| Mail sources run as subprocess CLIs (a new process per call). | In-process `MailSource` adapters. |
| Secrets live in a folder synced to Nextcloud. | Vault/KMS with envelope encryption. |
| Categories and reasons hard-coded in Bulgarian. | Internationalization. |
| Depends on a CLI subscription login that expires. | API-based providers behind a circuit breaker, with a local fallback. |

**Kept from the prototype:**
- the provider-agnostic mail-source contract;
- the category taxonomy and importance criteria;
- the conversation hints;
- on-demand body reading;
- the pending retry queue;
- backfill without notifications;
- strictly read-only mailbox access;
- logging cost and tokens per call.
