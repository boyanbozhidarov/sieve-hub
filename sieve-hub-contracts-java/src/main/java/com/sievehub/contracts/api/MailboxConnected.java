package com.sievehub.contracts.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sievehub.contracts.MailboxMessage;

/** Event from api. Start reading the mailbox. The reader loads settings and encrypted credentials from {@code api_read.v1_mailbox}. */
public record MailboxConnected(UUID messageId, UUID clientId, Instant occurredAt, UUID mailboxId)
        implements MailboxMessage {

    public MailboxConnected {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(mailboxId, "mailboxId");
    }
}
