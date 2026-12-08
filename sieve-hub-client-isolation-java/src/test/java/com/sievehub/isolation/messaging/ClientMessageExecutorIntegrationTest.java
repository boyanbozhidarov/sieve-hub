package com.sievehub.isolation.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.slf4j.MDC;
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
import com.sievehub.isolation.logging.MdcKeys;
import com.sievehub.isolation.model.ClientId;
import com.sievehub.isolation.support.IsolationContainers;
import com.sievehub.isolation.support.IsolationTestApplication;
import com.sievehub.isolation.support.LogCapture;
import com.sievehub.isolation.support.TestAuditTable;

/**
 * Runs as the PostgreSQL superuser, so row-level security on the view is not exercised here (the
 * api module tests it); this covers the client context, the transaction, the client filter, the MDC
 * and the access-denied audit. The view and the ownership function are stand-ins for api's.
 */
@SpringBootTest(classes = IsolationTestApplication.class,
        properties = "sieve.isolation.audit.table=" + TestAuditTable.NAME)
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
        jdbcClient.sql("""
                create or replace function api_read.v1_mailbox_owned_by_other_client(p_mailbox_id uuid)
                    returns boolean language sql stable as $$
                    select exists(select 1 from api_read.v1_mailbox m where m.id = p_mailbox_id
                        and m.client_id <> nullif(current_setting('app.client_id', true), '')::uuid)
                $$""").update();
        TestAuditTable.create(jdbcClient);
    }

    @Test
    void ownMailbox_runsHandlerInTheClientsContextAndTransaction() {
        AtomicReference<ClientId> context = new AtomicReference<>();
        AtomicReference<String> setting = new AtomicReference<>();
        AtomicReference<Map<String, String>> mdc = new AtomicReference<>();
        MailboxConnected message = connected(OWN_MAILBOX);

        boolean handled = executor.execute(message, () -> {
            context.set(ClientContext.current());
            mdc.set(MDC.getCopyOfContextMap());
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            setting.set(jdbcClient.sql("select current_setting('app.client_id', true)").query(String.class).single());
        });

        assertThat(handled).isTrue();
        assertThat(context.get()).isEqualTo(new ClientId(CLIENT));
        assertThat(setting.get()).isEqualTo(CLIENT.toString());
        assertThat(mdc.get()).containsExactlyInAnyOrderEntriesOf(Map.of(
                MdcKeys.CLIENT_ID, CLIENT.toString(),
                MdcKeys.MESSAGE_ID, message.messageId().toString(),
                MdcKeys.MESSAGE_TYPE, "MailboxConnected",
                MdcKeys.MAILBOX_ID, OWN_MAILBOX.toString()));
        assertThat(ClientContext.currentIfPresent()).isEmpty();
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void anotherClientsMailbox_isDroppedAndAudited() {
        MailboxConnected message = connected(FOREIGN_MAILBOX);

        try (LogCapture logs = LogCapture.start()) {
            assertThat(executor.execute(message, this::fail)).isFalse();

            assertThat(logs.events(event -> LogCapture.hasKeyValue(event, "event.action", "access_denied")))
                    .singleElement()
                    .satisfies(event -> assertThat(event.getMDCPropertyMap())
                            .containsEntry(MdcKeys.CLIENT_ID, CLIENT.toString())
                            .containsEntry(MdcKeys.MESSAGE_ID, message.messageId().toString()));
        }
        assertThat(TestAuditTable.rowsFor(jdbcClient, FOREIGN_MAILBOX))
                .filteredOn(row -> message.messageId().equals(row.get("message_id")))
                .singleElement()
                .satisfies(row -> assertThat(row.get("client_id")).isEqualTo(CLIENT));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void missingMailbox_isDroppedWithoutAudit() {
        UUID missing = UUID.randomUUID();

        assertThat(executor.execute(connected(missing), this::fail)).isFalse();

        assertThat(TestAuditTable.rowsFor(jdbcClient, missing)).isEmpty();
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
