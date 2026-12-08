package com.sievehub.isolation.config;

import jakarta.persistence.EntityManagerFactory;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.vault.authentication.TokenAuthentication;
import org.springframework.vault.client.VaultEndpoint;
import org.springframework.vault.core.VaultOperations;
import org.springframework.vault.core.VaultTemplate;

import com.sievehub.isolation.ClientCrypto;
import com.sievehub.isolation.ClientScopedJpaTransactionManager;
import com.sievehub.isolation.audit.AccessDeniedAudit;
import com.sievehub.isolation.messaging.ClientMessageExecutor;
import com.sievehub.isolation.messaging.MailboxOwnership;

/**
 * Registers the client-scoped transaction manager (in place of Spring Boot's JPA transaction
 * manager), a {@link TaskDecorator} that hands the client context and MDC to executor threads,
 * {@link ClientCrypto}, {@link AccessDeniedAudit} (when {@code sieve.isolation.audit.table} is set)
 * and, for services that consume messages and declare a {@link MailboxOwnership} bean,
 * {@link ClientMessageExecutor}, which then also requires {@link AccessDeniedAudit}.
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
    static class ContextPropagationConfiguration {

        @Bean
        @ConditionalOnMissingBean
        TaskDecorator clientContextTaskDecorator() {
            return new ClientContextTaskDecorator();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty("sieve.isolation.audit.table")
    @EnableConfigurationProperties(AuditProperties.class)
    static class AuditConfiguration {

        @Bean
        AccessDeniedAudit accessDeniedAudit(PlatformTransactionManager transactionManager, JdbcClient jdbcClient,
                                            AuditProperties properties) {
            return new AccessDeniedAudit(transactionManager, jdbcClient, properties.table());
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

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(MailboxOwnership.class)
    static class MessagingConfiguration {

        @Bean
        ClientMessageExecutor clientMessageExecutor(PlatformTransactionManager transactionManager,
                                                    MailboxOwnership mailboxOwnership,
                                                    AccessDeniedAudit accessDeniedAudit) {
            return new ClientMessageExecutor(transactionManager, mailboxOwnership, accessDeniedAudit);
        }
    }
}
