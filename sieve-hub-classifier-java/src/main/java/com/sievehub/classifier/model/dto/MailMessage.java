package com.sievehub.classifier.model.dto;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

import com.sievehub.classifier.model.enums.FolderRoleEnum;

/**
 * A received message, already decrypted and converted to plain text.
 *
 * @param messageId stable key of the message (provider id / Message-ID), unique within the mailbox
 */
public record MailMessage(
        String messageId,
        UUID clientId,
        UUID mailboxId,
        FolderRoleEnum folderRole,
        String from,
        String to,
        String subject,
        OffsetDateTime receivedAt,
        String bodyText,
        ThreadContext threadContext) {

    public MailMessage {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(mailboxId, "mailboxId");
        Objects.requireNonNull(folderRole, "folderRole");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(receivedAt, "receivedAt");
        Objects.requireNonNull(bodyText, "bodyText");
        Objects.requireNonNull(threadContext, "threadContext");
    }
}
