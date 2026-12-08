package com.sievehub.isolation.messaging;

import org.slf4j.MDC;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.contracts.MailboxMessage;
import com.sievehub.contracts.SieveMessage;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.audit.AccessDeniedAudit;
import com.sievehub.isolation.audit.AuditResourceTypeEnum;
import com.sievehub.isolation.logging.MdcKeys;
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
    private final AccessDeniedAudit accessDeniedAudit;

    public ClientMessageExecutor(PlatformTransactionManager transactionManager, MailboxOwnership mailboxOwnership,
                                 AccessDeniedAudit accessDeniedAudit) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.mailboxOwnership = mailboxOwnership;
        this.accessDeniedAudit = accessDeniedAudit;
    }

    /**
     * Runs {@code handler} inside {@code ClientContext.runAs(message.clientId())} and one new
     * transaction, so row-level security applies to everything it does. For a {@link MailboxMessage}
     * the mailbox must belong to that client first; otherwise the message is dropped, whether the
     * mailbox is another client's (audited as access denied) or was disconnected in the meantime.
     *
     * <p>The MDC carries the message id, type and mailbox id (plus the client id) while the message
     * is handled; they are removed afterwards.
     *
     * <p>Idempotency stays with the caller: the handler records {@code messageId} in its own schema
     * within this transaction and skips messages it has already processed.
     *
     * @return {@code false} when the message was dropped without running the handler
     */
    public boolean execute(SieveMessage message, Runnable handler) {
        MDC.put(MdcKeys.MESSAGE_ID, message.messageId().toString());
        MDC.put(MdcKeys.MESSAGE_TYPE, message.getClass().getSimpleName());
        if (message instanceof MailboxMessage mailboxMessage) {
            MDC.put(MdcKeys.MAILBOX_ID, mailboxMessage.mailboxId().toString());
        }
        try {
            return ClientContext.runAs(new ClientId(message.clientId()), () -> transactionTemplate.execute(status -> {
                if (message instanceof MailboxMessage mailboxMessage
                        && !mailboxOwnership.isOwnedByCurrentClient(mailboxMessage.mailboxId())) {
                    drop(mailboxMessage);
                    return false;
                }
                handler.run();
                return true;
            }));
        } finally {
            MDC.remove(MdcKeys.MESSAGE_ID);
            MDC.remove(MdcKeys.MESSAGE_TYPE);
            MDC.remove(MdcKeys.MAILBOX_ID);
        }
    }

    private void drop(MailboxMessage message) {
        if (mailboxOwnership.isOwnedByAnotherClient(message.mailboxId())) {
            accessDeniedAudit.record(AuditResourceTypeEnum.MAILBOX, message.mailboxId());
        } else {
            log.info("Dropped message: the mailbox no longer exists");
        }
    }
}
