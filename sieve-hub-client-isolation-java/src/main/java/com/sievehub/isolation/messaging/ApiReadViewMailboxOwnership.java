package com.sievehub.isolation.messaging;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;

import com.sievehub.isolation.ClientContext;

import lombok.RequiredArgsConstructor;

/**
 * Checks ownership through api's read contract, for services other than api. Row-level security
 * already limits the view {@code api_read.v1_mailbox} to the current client; the query filters by
 * client id as well, as a second, independent layer. The function
 * {@code api_read.v1_mailbox_owned_by_other_client} compares with the client of the transaction and
 * returns only a boolean.
 */
@RequiredArgsConstructor
public class ApiReadViewMailboxOwnership implements MailboxOwnership {

    static final String SQL =
            "select exists(select 1 from api_read.v1_mailbox where id = :id and client_id = :clientId)";
    static final String OTHER_CLIENT_SQL = "select api_read.v1_mailbox_owned_by_other_client(:id)";

    private final JdbcClient jdbcClient;

    @Override
    public boolean isOwnedByCurrentClient(UUID mailboxId) {
        return jdbcClient.sql(SQL)
                .param("id", mailboxId)
                .param("clientId", ClientContext.current().value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public boolean isOwnedByAnotherClient(UUID mailboxId) {
        return jdbcClient.sql(OTHER_CLIENT_SQL)
                .param("id", mailboxId)
                .query(Boolean.class)
                .single();
    }
}
