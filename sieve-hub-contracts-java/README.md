# sieve-hub-contracts

Messages (commands and events) that Sieve Hub services exchange through RabbitMQ
(`PROJECT_PLAN.md` 1.10). DTOs only, no business logic, no dependencies.

- Every message implements `SieveMessage` (`messageId` = idempotency key, `clientId`, `occurredAt`);
  mailbox messages implement `MailboxMessage` (`mailboxId`). Messages carry ids only.
- Wire format: the JSON body is the record itself. The AMQP properties carry `message-id`, `type`
  (= routing key, see `MessageTypeEnum`), `timestamp` and the header `schema-version`.
- One topic exchange per producing service (`Exchanges`).

| Message | Producer → consumers |
|---|---|
| `api.MailboxConnected` | api → mailbox-reader |
| `api.MailboxDisconnected` | api → mailbox-reader, classifier, notification |

The other messages of the plan are added together with the code that produces them.

```bash
mvn install
```
