package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sievehub.api.support.AbstractApiIntegrationTest;
import com.sievehub.api.support.LogCapture;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.logging.MdcKeys;
import com.sievehub.isolation.model.ClientId;

import tools.jackson.databind.JsonNode;

/** PROJECT_PLAN 2.10: client A can never read, list, change or disconnect anything of client B. */
class CrossClientAccessTest extends AbstractApiIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void otherClientsMailboxLooksExactlyLikeAMissingOne() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID alicesMailbox = connectMailbox(alice, "alice-app-password");

        String foreign = getAs("/api/mailboxes/" + alicesMailbox, bob.token())
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missing = getAs("/api/mailboxes/" + UUID.randomUUID(), bob.token())
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();

        assertThat(foreign).isEqualTo(missing);
        getAs("/api/mailboxes/" + alicesMailbox, alice.token()).andExpect(status().isOk());
    }

    @Test
    void clientCannotDeleteAnotherClientsMailbox() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID alicesMailbox = connectMailbox(alice, "alice-app-password");

        mockMvc.perform(delete("/api/mailboxes/" + alicesMailbox).header(HttpHeaders.AUTHORIZATION, bearer(bob)))
                .andExpect(status().isNotFound());

        getAs("/api/mailboxes/" + alicesMailbox, alice.token()).andExpect(status().isOk());
    }

    @Test
    void listContainsOnlyOwnMailboxes() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID alicesMailbox = connectMailbox(alice, "alice-app-password");
        UUID bobsMailbox = connectMailbox(bob, "bob-app-password");

        JsonNode alicesList = json(getAs("/api/mailboxes", alice.token()).andExpect(status().isOk()));
        JsonNode bobsList = json(getAs("/api/mailboxes", bob.token()).andExpect(status().isOk()));

        assertThat(alicesList.findValuesAsString("id")).containsExactly(alicesMailbox.toString());
        assertThat(bobsList.findValuesAsString("id")).containsExactly(bobsMailbox.toString());
    }

    @Test
    void clientIdInRequestBodyIsIgnored() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();

        JsonNode created = json(postJson("/api/mailboxes", alice.token(), Map.of(
                "displayName", "Sneaky", "host", "imap.example.com", "port", 993, "username", "x",
                "appPassword", "pw", "clientId", bob.id().toString())).andExpect(status().isCreated()));

        String mailboxId = created.get("id").stringValue();
        getAs("/api/mailboxes/" + mailboxId, alice.token()).andExpect(status().isOk());
        getAs("/api/mailboxes/" + mailboxId, bob.token()).andExpect(status().isNotFound());
    }

    @Test
    void appPasswordIsNeverReturned() throws Exception {
        TestClient alice = newClient();
        UUID mailbox = connectMailbox(alice, "very-secret-app-password");

        String single = getAs("/api/mailboxes/" + mailbox, alice.token()).andReturn().getResponse().getContentAsString();
        String list = getAs("/api/mailboxes", alice.token()).andReturn().getResponse().getContentAsString();

        assertThat(single).doesNotContain("very-secret-app-password").doesNotContainIgnoringCase("password");
        assertThat(list).doesNotContain("very-secret-app-password").doesNotContainIgnoringCase("password");
    }

    @Test
    void currentClientIsTheTokensClient() throws Exception {
        TestClient alice = newClient();

        JsonNode current = json(getAs("/api/clients/current", alice.token()).andExpect(status().isOk()));

        assertThat(current.get("id").stringValue()).isEqualTo(alice.id().toString());
        assertThat(current.get("username").stringValue()).isEqualTo(alice.username());
    }

    @Test
    void requestsWithoutValidTokenAreRejected() throws Exception {
        TestClient alice = newClient();

        mockMvc.perform(get("/api/mailboxes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/mailboxes").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        getAs("/api/mailboxes", token(alice.id(), "another-secret-of-at-least-32-bytes!", Instant.now().plusSeconds(600)))
                .andExpect(status().isUnauthorized());
        getAs("/api/mailboxes", token(alice.id(), new String(java.util.Base64.getDecoder().decode(JWT_SECRET)),
                Instant.now().minusSeconds(3600)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginFailuresLookTheSameForUnknownUserAndWrongPassword() throws Exception {
        TestClient alice = newClient();

        String wrongPassword = postJson("/api/auth/login", null, Map.of("username", alice.username(), "password", "wrong"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownUser = postJson("/api/auth/login", null, Map.of("username", "nobody-here", "password", "wrong"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        assertThat(wrongPassword).isEqualTo(unknownUser);
    }

    @Test
    void duplicateUsernameIsRejected() throws Exception {
        TestClient alice = newClient();

        postJson("/api/auth/register", null, Map.of("username", alice.username().toUpperCase(), "password", PASSWORD))
                .andExpect(status().isConflict());
    }

    @Test
    void attemptsOnAnotherClientsMailboxAreAuditedButMissingMailboxesAreNot() throws Exception {
        TestClient alice = newClient();
        TestClient bob = newClient();
        UUID alicesMailbox = connectMailbox(alice, "alice-app-password");
        UUID missing = UUID.randomUUID();

        try (LogCapture logs = LogCapture.start()) {
            getAs("/api/mailboxes/" + alicesMailbox, bob.token()).andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/mailboxes/" + alicesMailbox).header(HttpHeaders.AUTHORIZATION, bearer(bob)))
                    .andExpect(status().isNotFound());
            getAs("/api/mailboxes/" + missing, bob.token()).andExpect(status().isNotFound());

            assertThat(logs.events(event -> LogCapture.hasKeyValue(event, "event.action", "access_denied")))
                    .hasSize(2)
                    .allSatisfy(event -> assertThat(event.getMDCPropertyMap())
                            .containsEntry(MdcKeys.CLIENT_ID, bob.id().toString())
                            .containsKey(MdcKeys.REQUEST_ID));
        }

        List<Map<String, Object>> bobsEvents = auditEvents(bob);
        assertThat(bobsEvents).hasSize(2).allSatisfy(row -> {
            assertThat(row.get("resource_id")).isEqualTo(alicesMailbox);
            assertThat(row.get("resource_type")).isEqualTo("MAILBOX");
            assertThat(row.get("event_type")).isEqualTo("ACCESS_DENIED");
            assertThat(row.get("request_id")).isNotNull();
        });
        assertThat(auditEvents(alice)).isEmpty();
        getAs("/api/mailboxes/" + alicesMailbox, alice.token()).andExpect(status().isOk());
    }

    private List<Map<String, Object>> auditEvents(TestClient client) {
        return ClientContext.runAs(new ClientId(client.id()), () -> transactionTemplate.execute(status ->
                jdbcTemplate.queryForList("select * from api.audit_event where client_id = ?", client.id())));
    }

    private static String bearer(TestClient client) {
        return "Bearer " + client.token();
    }

    private static String token(UUID subject, String secret, Instant expiresAt) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(
                new ImmutableSecret<>(new SecretKeySpec(secret.getBytes(), "HmacSHA256")));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("sieve-hub-api")
                .subject(subject.toString())
                .issuedAt(expiresAt.minusSeconds(3600))
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
