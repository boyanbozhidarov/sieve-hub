package com.sievehub.isolation.messaging;

import java.util.UUID;

/**
 * Checks that a mailbox named in a message belongs to the client in {@code ClientContext}. Both
 * methods must run inside a transaction of the client-scoped transaction manager, so the database
 * sees the client.
 */
public interface MailboxOwnership {

    /** @return {@code false} both for another client's mailbox and for a mailbox that no longer exists */
    boolean isOwnedByCurrentClient(UUID mailboxId);

    /**
     * Tells a foreign mailbox apart from a missing one, which row-level security alone cannot, so
     * that only real cross-client attempts are audited.
     *
     * @return {@code true} only when the mailbox exists and belongs to another client
     */
    boolean isOwnedByAnotherClient(UUID mailboxId);
}
