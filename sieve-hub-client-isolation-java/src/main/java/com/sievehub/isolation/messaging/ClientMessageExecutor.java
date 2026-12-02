package com.sievehub.isolation.messaging;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.contracts.MailboxMessage;
import com.sievehub.contracts.SieveMessage;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.model.ClientId;

import lombok.extern.slf4j.Slf4j;

/**
 * Runs the handling of one consumed message for the client the message belongs to (plan 1.10,
 * "Client context").
 */
@Slf4j
public class ClientMessageExecutor {

    private final TransactionTemplate transactionTemplate;
    private final MailboxOwnership mailboxOwnership;

    public ClientMessageExecutor(PlatformTransactionManager transactionManager, MailboxOwnership mailboxOwnership) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.mailboxOwnership = mailboxOwnership;
    }

    /**
     * Runs {@code handler} inside {@code ClientContext.runAs(message.clientId())} and one new
     * transaction, so row-level security applies to everything it does. For a {@link MailboxMessage}
     * the mailbox must belong to that client first; otherwise the message is dropped, whether the
     * mailbox is another client's or was disconnected in the meantime.
     *
     * <p>Idempotency stays with the caller: the handler records {@code messageId} in its own schema
     * within this transaction and skips messages it has already processed.
     *
     * @return {@code false} when the message was dropped without running the handler
     */
    public boolean execute(SieveMessage message, Runnable handler) {
        return ClientContext.runAs(new ClientId(message.clientId()), () -> transactionTemplate.execute(status -> {
            if (message instanceof MailboxMessage mailboxMessage
                    && !mailboxOwnership.isOwnedByCurrentClient(mailboxMessage.mailboxId())) {
                log.warn("Dropped message {}: mailbox {} does not belong to client {}",
                        message.messageId(), mailboxMessage.mailboxId(), message.clientId());
                return false;
            }
            handler.run();
            return true;
        }));
    }
}
