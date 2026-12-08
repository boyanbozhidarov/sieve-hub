package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sievehub.api.support.AbstractApiIntegrationTest;
import com.sievehub.api.support.LogCapture;

/** PROJECT_PLAN 2.2, 2.10: logs carry ids only, never credentials, tokens or mailbox data. */
class NoSecretsInLogsTest extends AbstractApiIntegrationTest {

    @Test
    void registrationLoginAndMailboxFlowsLogNoSecrets() throws Exception {
        String appPassword = "app-secret-" + UUID.randomUUID();
        String mailboxUser = "owner-" + UUID.randomUUID() + "@example.com";

        String logged;
        TestClient alice;
        try (LogCapture logs = LogCapture.start()) {
            alice = newClient();
            TestClient bob = newClient();
            postJson("/api/auth/login", null, Map.of("username", alice.username(), "password", "wrong-password-xyz"))
                    .andExpect(status().isUnauthorized());
            postJson("/api/auth/login", null, Map.of("username", "nobody-" + UUID.randomUUID(), "password", PASSWORD))
                    .andExpect(status().isUnauthorized());
            String mailboxId = json(postJson("/api/mailboxes", alice.token(), Map.of(
                    "displayName", "Work", "host", "imap.example.com", "port", 993,
                    "username", mailboxUser, "appPassword", appPassword))
                    .andExpect(status().isCreated())).get("id").stringValue();
            getAs("/api/mailboxes/" + mailboxId, bob.token()).andExpect(status().isNotFound());
            logged = logs.render();
        }

        assertThat(logged)
                .contains("Login succeeded", "Mailbox connected", "access_denied")
                .doesNotContain(PASSWORD, "wrong-password-xyz", appPassword, mailboxUser, "vault:v1:", "$argon2",
                        alice.token(), alice.username(), "nobody-");
    }
}
