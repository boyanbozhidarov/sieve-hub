# sieve-hub-client-isolation

Shared library that enforces client isolation the same way in every Sieve Hub service
(`PROJECT_PLAN.md` 2.10). Plain jar with Spring Boot auto-configuration.

| Piece | What it does |
|---|---|
| `ClientContext` | The client of the current thread, settable only for one call via `runAs(clientId, …)`; always restored, never leaks to pooled or virtual threads. |
| `ClientScopedJpaTransactionManager` | Replaces Boot's JPA transaction manager. Every transaction starts with `set_config('app.client_id', <client>, true)` (= `SET LOCAL`). Without a client it is `''`, so RLS-protected tables return nothing and reject writes. |
| `ClientCrypto` | Vault Transit encryption with one key per client (`<key-prefix><clientId>`). `encrypt`/`decrypt` always use the key of the client in `ClientContext`; another client's ciphertext is rejected. `destroyClientKey` = crypto-shredding. |
| `messaging.ClientMessageExecutor` | For consumers: runs the handling of one message (`sieve-hub-contracts`) in `runAs(message.clientId())` and one transaction, with `messageId`, `messageType` and `mailboxId` in the MDC. A mailbox message is dropped unless its mailbox belongs to that client; another client's mailbox is also audited. Registered when the service declares a `MailboxOwnership` bean, e.g. `ApiReadViewMailboxOwnership` (reads `api_read.v1_mailbox` and `api_read.v1_mailbox_owned_by_other_client`), and requires `AccessDeniedAudit`. Idempotency stays with the consumer: record the `messageId` in your schema inside the handler. |
| `audit.AccessDeniedAudit` | Records a denied attempt to reach another client's data: one row in the service's `audit_event` table (own transaction, survives rollback) and a WARN with `event.action=access_denied`. Registered when `sieve.isolation.audit.table` is set. |
| `logging.MdcKeys` | The MDC key names shared by all services (`requestId`, `clientId`, `messageId`, `mailboxId`, `messageType`). `runAs` keeps `clientId` in the MDC; `ClientContext.wrap` and the auto-configured `TaskDecorator` hand context and MDC to other threads. |

## Use
```xml
<dependency>
    <groupId>com.sievehub</groupId>
    <artifactId>sieve-hub-client-isolation</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```
```yaml
sieve:
  isolation:
    vault:
      uri: ${SIEVE_VAULT_URI}
      token: ${SIEVE_VAULT_TOKEN}
      transit-mount: transit
      key-prefix: client-
    audit:
      table: myservice.audit_event   # same columns as api's V4__audit_event.sql, RLS FORCE, INSERT/SELECT only
```
RLS policies compare with `nullif(current_setting('app.client_id', true), '')::uuid`. The application
must connect with a role that does not own the tables and has no `BYPASSRLS` (superusers bypass RLS).

## Build and test
Depends on `sieve-hub-contracts`; install that first.
```bash
mvn install    # Testcontainers: PostgreSQL 18 + Vault 2.2 (Docker required)
```
