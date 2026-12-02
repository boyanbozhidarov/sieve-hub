package com.sievehub.contracts;

import java.util.UUID;

/**
 * A message about one mailbox. Consumers check that the mailbox belongs to {@link #clientId()}
 * before they process it.
 */
public interface MailboxMessage extends SieveMessage {

    UUID mailboxId();
}
