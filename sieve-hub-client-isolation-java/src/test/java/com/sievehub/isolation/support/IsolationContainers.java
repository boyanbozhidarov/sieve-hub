package com.sievehub.isolation.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.vault.VaultContainer;

@TestConfiguration(proxyBeanMethods = false)
public class IsolationContainers {

    public static final String VAULT_TOKEN = "test-root-token";

    public static final VaultContainer<?> VAULT = new VaultContainer<>("hashicorp/vault:2.2.2")
            .withVaultToken(VAULT_TOKEN)
            .withInitCommand("secrets enable transit");

    static {
        VAULT.start();
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }
}
