package com.sievehub.contracts.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sievehub.contracts.MailboxMessage;

/** Event from api. Stop reading the mailbox and delete its data in every schema. The mailbox no longer exists in api. */
public record MailboxDisconnected(UUID messageId, UUID clientId, Instant occurredAt, UUID mailboxId)
        implements MailboxMessage {

    public MailboxDisconnected {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(mailboxId, "mailboxId");
    }
}
