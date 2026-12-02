package com.sievehub.isolation.messaging;

import java.util.UUID;

/** Checks that a mailbox named in a message belongs to the client in {@code ClientContext}. */
public interface MailboxOwnership {

    /**
     * Must run inside a transaction of the client-scoped transaction manager, so row-level
     * security sees the client.
     *
     * @return {@code false} both for another client's mailbox and for a mailbox that no longer exists
     */
    boolean isOwnedByCurrentClient(UUID mailboxId);
}
