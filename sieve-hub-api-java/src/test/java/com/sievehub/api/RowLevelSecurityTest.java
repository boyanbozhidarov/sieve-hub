package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.api.repository.MailboxRepository;
import com.sievehub.api.support.AbstractApiIntegrationTest;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.ClientCrypto;
import com.sievehub.isolation.exception.ClientCryptoException;
import com.sievehub.isolation.model.ClientId;

/** Database and encryption layers of client isolation, below the HTTP layer. */
class RowLevelSecurityTest extends AbstractApiIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private MailboxRepository mailboxRepository;
    @Autowired
    private ClientCrypto clientCrypto;

    @Test
    void applicationRoleOwnsNothingAndCannotBypassRls() {
        assertThat(jdbcTemplate.queryForObject("select current_user", String.class)).isEqualTo("sieve_api_app");
        assertThat(jdbcTemplate.queryForObject(
                "select rolsuper or rolbypassrls from pg_roles where rolname = current_user", Boolean.class)).isFalse();
        assertThat(jdbcTemplate.queryForList(
                "select distinct tableowner from pg_tables where schemaname = 'api'", String.class))
                .containsExactly("sieve_api_migrator");
    }

    @Test
    void rowsAreInvisibleWithoutOrWithAnotherClientContext() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID mailbox = connectMailbox(alice, "pw");

        assertThat(countMailboxes(mailbox)).isZero();
        assertThat(ClientContext.runAs(new ClientId(bob.id()), () -> countMailboxes(mailbox))).isZero();
        assertThat(ClientContext.runAs(new ClientId(alice.id()), () -> countMailboxes(mailbox))).isOne();
        assertThat(mailboxRepository.findById(mailbox)).isEmpty();
    }

    @Test
    void writingRowsForAnotherClientIsRejected() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();

        assertThatThrownBy(() -> ClientContext.runAs(new ClientId(bob.id()), () -> transactionTemplate.execute(status ->
                jdbcTemplate.update("insert into api.mailbox (id, client_id, display_name, provider, host, port, username)"
                        + " values (?, ?, 'x', 'IMAP', 'h', 993, 'u')", UUID.randomUUID(), alice.id()))))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void auditEventsAreAppendOnlyForTheApplication() throws Exception {
        TestClient alice = newClient();
        ClientId client = new ClientId(alice.id());
        UUID eventId = UUID.randomUUID();
        ClientContext.runAs(client, () -> transactionTemplate.execute(status -> jdbcTemplate.update(
                "insert into api.audit_event (id, client_id, occurred_at, event_type, resource_type, resource_id)"
                        + " values (?, ?, now(), 'ACCESS_DENIED', 'MAILBOX', ?)", eventId, alice.id(), UUID.randomUUID())));

        for (String statement : List.of("update api.audit_event set resource_type = 'X' where id = ?",
                "delete from api.audit_event where id = ?")) {
            assertThatThrownBy(() -> ClientContext.runAs(client, () -> transactionTemplate.execute(status ->
                    jdbcTemplate.update(statement, eventId))))
                    .as(statement)
                    .isInstanceOf(DataAccessException.class)
                    .rootCause().hasMessageContaining("permission denied");
        }
    }

    @Test
    void auditEventsOfAnotherClientCanNeitherBeWrittenNorRead() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();

        assertThatThrownBy(() -> ClientContext.runAs(new ClientId(bob.id()), () -> transactionTemplate.execute(status ->
                jdbcTemplate.update("insert into api.audit_event"
                        + " (id, client_id, occurred_at, event_type, resource_type, resource_id)"
                        + " values (?, ?, now(), 'ACCESS_DENIED', 'MAILBOX', ?)",
                        UUID.randomUUID(), alice.id(), UUID.randomUUID()))))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void rowSecurityCannotBeSwitchedOff() {
        assertThatThrownBy(() -> transactionTemplate.execute(status -> {
            jdbcTemplate.execute("set local row_security = off");
            return jdbcTemplate.queryForObject("select count(*) from api.mailbox", Long.class);
        })).isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("would be affected by row-level security policy");
    }

    @Test
    void storedCredentialIsCiphertextOnlyItsOwnerCanDecrypt() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID mailbox = connectMailbox(alice, "alice-app-password");

        String ciphertext = ClientContext.runAs(new ClientId(alice.id()), () -> transactionTemplate.execute(status ->
                jdbcTemplate.queryForObject("select secret_ciphertext from api.mailbox_credential where mailbox_id = ?",
                        String.class, mailbox)));

        assertThat(ciphertext).startsWith("vault:v1:").doesNotContain("alice-app-password");
        assertThat(ClientContext.runAs(new ClientId(alice.id()), () -> clientCrypto.decrypt(ciphertext)))
                .isEqualTo("alice-app-password");
        assertThatThrownBy(() -> ClientContext.runAs(new ClientId(bob.id()), () -> clientCrypto.decrypt(ciphertext)))
                .isInstanceOf(ClientCryptoException.class);
    }

    private long countMailboxes(UUID mailboxId) {
        return transactionTemplate.execute(status ->
                jdbcTemplate.queryForObject("select count(*) from api.mailbox where id = ?", Long.class, mailboxId));
    }
}
