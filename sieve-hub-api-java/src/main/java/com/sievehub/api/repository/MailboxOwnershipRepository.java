package com.sievehub.api.repository;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * Tells another client's mailbox apart from a missing one through the
 * {@code api.mailbox_owned_by_other_client} security definer function, which compares with the client
 * of the current transaction and returns only a boolean. Used for the audit log only; the answer to
 * the client stays the same 404 either way.
 */
@Repository
@RequiredArgsConstructor
public class MailboxOwnershipRepository {

    private final JdbcClient jdbcClient;

    public boolean isOwnedByAnotherClient(UUID mailboxId) {
        return jdbcClient.sql("select api.mailbox_owned_by_other_client(:id)")
                .param("id", mailboxId)
                .query(Boolean.class)
                .single();
    }
}
