package com.sievehub.isolation.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.sievehub.contracts.SieveMessage;
import com.sievehub.contracts.api.MailboxConnected;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.model.ClientId;
import com.sievehub.isolation.support.IsolationContainers;
import com.sievehub.isolation.support.IsolationTestApplication;

/**
 * Runs as the PostgreSQL superuser, so row-level security on the view is not exercised here (the
 * api module tests it); this covers the client context, the transaction and the client filter.
 */
@SpringBootTest(classes = IsolationTestApplication.class)
@Import({IsolationContainers.class, ClientMessageExecutorIntegrationTest.OwnershipConfiguration.class})
class ClientMessageExecutorIntegrationTest {

    private static final UUID CLIENT = UUID.randomUUID();
    private static final UUID OTHER_CLIENT = UUID.randomUUID();
    private static final UUID OWN_MAILBOX = UUID.randomUUID();
    private static final UUID FOREIGN_MAILBOX = UUID.randomUUID();

    @Autowired
    private ClientMessageExecutor executor;
    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void apiReadView() {
        jdbcClient.sql("create schema if not exists api_read").update();
        jdbcClient.sql("create table if not exists api_read.v1_mailbox (id uuid primary key, client_id uuid not null)")
                .update();
        jdbcClient.sql("insert into api_read.v1_mailbox values (:own, :client), (:foreign, :other) on conflict do nothing")
                .param("own", OWN_MAILBOX).param("client", CLIENT)
                .param("foreign", FOREIGN_MAILBOX).param("other", OTHER_CLIENT)
                .update();
    }

    @Test
    void ownMailbox_runsHandlerInTheClientsContextAndTransaction() {
        AtomicReference<ClientId> context = new AtomicReference<>();
        AtomicReference<String> setting = new AtomicReference<>();

        boolean handled = executor.execute(connected(OWN_MAILBOX), () -> {
            context.set(ClientContext.current());
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            setting.set(jdbcClient.sql("select current_setting('app.client_id', true)").query(String.class).single());
        });

        assertThat(handled).isTrue();
        assertThat(context.get()).isEqualTo(new ClientId(CLIENT));
        assertThat(setting.get()).isEqualTo(CLIENT.toString());
        assertThat(ClientContext.currentIfPresent()).isEmpty();
    }

    @Test
    void anotherClientsMailbox_isDropped() {
        assertThat(executor.execute(connected(FOREIGN_MAILBOX), this::fail)).isFalse();
    }

    @Test
    void missingMailbox_isDropped() {
        assertThat(executor.execute(connected(UUID.randomUUID()), this::fail)).isFalse();
    }

    @Test
    void messageWithoutMailbox_needsNoOwnershipCheck() {
        SieveMessage clientMessage = new ClientOnlyMessage(UUID.randomUUID(), CLIENT, Instant.now());

        assertThat(executor.execute(clientMessage, () -> { })).isTrue();
    }

    private static MailboxConnected connected(UUID mailboxId) {
        return new MailboxConnected(UUID.randomUUID(), CLIENT, Instant.now(), mailboxId);
    }

    private void fail() {
        throw new AssertionError("handler must not run");
    }

    private record ClientOnlyMessage(UUID messageId, UUID clientId, Instant occurredAt) implements SieveMessage {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OwnershipConfiguration {

        @Bean
        MailboxOwnership mailboxOwnership(JdbcClient jdbcClient) {
            return new ApiReadViewMailboxOwnership(jdbcClient);
        }
    }
}
