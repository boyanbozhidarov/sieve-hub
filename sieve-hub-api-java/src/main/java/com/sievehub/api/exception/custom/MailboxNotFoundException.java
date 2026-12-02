package com.sievehub.api.exception.custom;

import java.util.UUID;

/** The mailbox does not exist or belongs to another client; both cases are deliberately the same. */
public class MailboxNotFoundException extends RuntimeException {

    public MailboxNotFoundException(UUID mailboxId) {
        super("Mailbox not found: " + mailboxId);
    }
}
