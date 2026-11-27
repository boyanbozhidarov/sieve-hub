package com.sievehub.isolation;

import jakarta.persistence.EntityManagerFactory;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.vault.authentication.TokenAuthentication;
import org.springframework.vault.client.VaultEndpoint;
import org.springframework.vault.core.VaultOperations;
import org.springframework.vault.core.VaultTemplate;

/**
 * Registers the client-scoped transaction manager (in place of Spring Boot's JPA transaction
 * manager) and {@link ClientCrypto}.
 */
@AutoConfiguration(beforeName = "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
public class ClientIsolationAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({EntityManagerFactory.class, JpaTransactionManager.class})
    static class TransactionConfiguration {

        @Bean
        ClientScopedJpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
            return new ClientScopedJpaTransactionManager(entityManagerFactory);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty("sieve.isolation.vault.uri")
    @EnableConfigurationProperties(ClientIsolationProperties.class)
    static class CryptoConfiguration {

        @Bean
        @ConditionalOnMissingBean
        VaultOperations vaultOperations(ClientIsolationProperties properties) {
            ClientIsolationProperties.Vault vault = properties.vault();
            return new VaultTemplate(VaultEndpoint.from(vault.uri()), new TokenAuthentication(vault.token()));
        }

        @Bean
        ClientCrypto clientCrypto(VaultOperations vaultOperations, ClientIsolationProperties properties) {
            ClientIsolationProperties.Vault vault = properties.vault();
            return new ClientCrypto(vaultOperations.opsForTransit(vault.transitMount()), vault.keyPrefix());
        }
    }
}
