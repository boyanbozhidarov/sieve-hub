package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sievehub.api.support.AbstractApiIntegrationTest;

/**
 * The mailbox-reader's view of api data: row-level security still applies through the view, and the
 * reader cannot touch api's tables.
 */
class ApiReadViewTest extends AbstractApiIntegrationTest {

    @Test
    void readerSeesOnlyTheMailboxesOfTheClientItWorksFor() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID aliceMailbox = connectMailbox(alice, "alice-pw");
        connectMailbox(bob, "bob-pw");

        try (Connection reader = readerConnection()) {
            List<MailboxRow> rows = selectMailboxes(reader, alice.id().toString());

            assertThat(rows).extracting(MailboxRow::id).containsExactly(aliceMailbox);
            assertThat(rows.getFirst().clientId()).isEqualTo(alice.id());
            assertThat(rows.getFirst().secretCiphertext()).startsWith("vault:v1:").doesNotContain("alice-pw");
        }
    }

    @Test
    void readerWithoutClientContextSeesNothing() throws Exception {
        connectMailbox(newClient(), "pw");

        try (Connection reader = readerConnection()) {
            assertThat(selectMailboxes(reader, "")).isEmpty();
        }
    }

    @Test
    void readerHasNoAccessToApiTables() throws Exception {
        try (Connection reader = readerConnection()) {
            for (String table : List.of("api.mailbox", "api.mailbox_credential", "api.client", "api.outbox")) {
                assertThatThrownBy(() -> reader.createStatement().executeQuery("select * from " + table))
                        .as(table)
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("permission denied");
            }
        }
    }

    @Test
    void readerCanTellAnotherClientsMailboxFromAMissingOne() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID aliceMailbox = connectMailbox(alice, "alice-pw");

        try (Connection reader = readerConnection()) {
            assertThat(ownedByOtherClient(reader, bob.id().toString(), aliceMailbox)).isTrue();
            assertThat(ownedByOtherClient(reader, alice.id().toString(), aliceMailbox)).isFalse();
            assertThat(ownedByOtherClient(reader, bob.id().toString(), UUID.randomUUID())).isFalse();
            assertThat(ownedByOtherClient(reader, "", aliceMailbox)).isFalse();
        }
    }

    private static Connection readerConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), "sieve_mailbox_reader_app", MAILBOX_READER_PASSWORD);
    }

    /** Sets {@code app.client_id} for one transaction, as the client-isolation library does. */
    private static List<MailboxRow> selectMailboxes(Connection connection, String clientId) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement setClient = connection.prepareStatement("select set_config('app.client_id', ?, true)");
             PreparedStatement select = connection.prepareStatement(
                     "select id, client_id, secret_ciphertext from api_read.v1_mailbox")) {
            setClient.setString(1, clientId);
            setClient.execute();
            List<MailboxRow> rows = new ArrayList<>();
            try (ResultSet rs = select.executeQuery()) {
                while (rs.next()) {
                    rows.add(new MailboxRow(rs.getObject("id", UUID.class), rs.getObject("client_id", UUID.class),
                            rs.getString("secret_ciphertext")));
                }
            }
            return rows;
        } finally {
            connection.rollback();
        }
    }

    private static boolean ownedByOtherClient(Connection connection, String clientId, UUID mailboxId)
            throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement setClient = connection.prepareStatement("select set_config('app.client_id', ?, true)");
             PreparedStatement select = connection.prepareStatement(
                     "select api_read.v1_mailbox_owned_by_other_client(?)")) {
            setClient.setString(1, clientId);
            setClient.execute();
            select.setObject(1, mailboxId);
            try (ResultSet rs = select.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        } finally {
            connection.rollback();
        }
    }

    private record MailboxRow(UUID id, UUID clientId, String secretCiphertext) {
    }
}
