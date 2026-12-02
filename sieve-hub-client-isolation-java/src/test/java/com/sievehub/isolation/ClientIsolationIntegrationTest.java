package com.sievehub.isolation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

import com.sievehub.isolation.exception.ClientCryptoException;
import com.sievehub.isolation.exception.MissingClientContextException;
import com.sievehub.isolation.model.ClientId;
import com.sievehub.isolation.support.ClientSettingReader;
import com.sievehub.isolation.support.IsolationContainers;
import com.sievehub.isolation.support.IsolationTestApplication;

@SpringBootTest(classes = IsolationTestApplication.class)
@Import(IsolationContainers.class)
class ClientIsolationIntegrationTest {

    private static final ClientId A = new ClientId(UUID.randomUUID());
    private static final ClientId B = new ClientId(UUID.randomUUID());

    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private ClientSettingReader settingReader;
    @Autowired
    private ClientCrypto crypto;

    @DynamicPropertySource
    static void vault(DynamicPropertyRegistry registry) {
        registry.add("sieve.isolation.vault.uri", IsolationContainers.VAULT::getHttpHostAddress);
        registry.add("sieve.isolation.vault.token", () -> IsolationContainers.VAULT_TOKEN);
        registry.add("sieve.isolation.vault.transit-mount", () -> "transit");
        registry.add("sieve.isolation.vault.key-prefix", () -> "client-");
    }

    @Test
    void clientScopedTransactionManagerReplacesBootDefault() {
        assertThat(transactionManager).isInstanceOf(ClientScopedJpaTransactionManager.class);
    }

    @Test
    void transaction_setsClientIdFromContext() {
        assertThat(ClientContext.runAs(A, settingReader::currentSetting)).isEqualTo(A.toString());
        assertThat(ClientContext.runAs(B, settingReader::currentSettingInWriteTransaction)).isEqualTo(B.toString());
    }

    @Test
    void transaction_withoutContext_hasEmptyClientId() {
        ClientContext.runAs(A, settingReader::currentSetting);

        assertThat(settingReader.currentSetting()).isEmpty();
    }

    @Test
    void crypto_roundTripsWithTheClientsOwnKey() {
        crypto.createClientKey(A);

        String ciphertext = ClientContext.runAs(A, () -> crypto.encrypt("app-password-123"));

        assertThat(ciphertext).startsWith("vault:v1:").doesNotContain("app-password-123");
        assertThat(ClientContext.runAs(A, () -> crypto.decrypt(ciphertext))).isEqualTo("app-password-123");
    }

    @Test
    void crypto_refusesCiphertextOfAnotherClient() {
        ClientId owner = new ClientId(UUID.randomUUID());
        ClientId attacker = new ClientId(UUID.randomUUID());
        crypto.createClientKey(owner);
        crypto.createClientKey(attacker);
        String ciphertext = ClientContext.runAs(owner, () -> crypto.encrypt("secret"));

        assertThatThrownBy(() -> ClientContext.runAs(attacker, () -> crypto.decrypt(ciphertext)))
                .isInstanceOf(ClientCryptoException.class);
    }

    @Test
    void crypto_withoutContext_throws() {
        assertThatThrownBy(() -> crypto.encrypt("secret")).isInstanceOf(MissingClientContextException.class);
    }

    @Test
    void crypto_destroyedKeyMakesDataUnreadable() {
        ClientId client = new ClientId(UUID.randomUUID());
        crypto.createClientKey(client);
        String ciphertext = ClientContext.runAs(client, () -> crypto.encrypt("secret"));

        crypto.destroyClientKey(client);

        assertThatThrownBy(() -> ClientContext.runAs(client, () -> crypto.decrypt(ciphertext)))
                .isInstanceOf(ClientCryptoException.class);
    }
}
