package com.sievehub.isolation.messaging;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;

import com.sievehub.isolation.ClientContext;

import lombok.RequiredArgsConstructor;

/**
 * Checks ownership through api's read-only view {@code api_read.v1_mailbox}, for services other
 * than api. Row-level security already limits the view to the current client; the query filters by
 * client id as well, as a second, independent layer.
 */
@RequiredArgsConstructor
public class ApiReadViewMailboxOwnership implements MailboxOwnership {

    static final String SQL =
            "select exists(select 1 from api_read.v1_mailbox where id = :id and client_id = :clientId)";

    private final JdbcClient jdbcClient;

    @Override
    public boolean isOwnedByCurrentClient(UUID mailboxId) {
        return jdbcClient.sql(SQL)
                .param("id", mailboxId)
                .param("clientId", ClientContext.current().value())
                .query(Boolean.class)
                .single();
    }
}
