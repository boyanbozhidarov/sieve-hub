package com.sievehub.isolation;

import jakarta.persistence.EntityManagerFactory;

import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.sievehub.isolation.model.ClientId;

/**
 * Sets the PostgreSQL setting {@code app.client_id} at the start of every transaction, from
 * {@link ClientContext}. Row-level security policies compare {@code client_id} columns with it.
 *
 * <p>The setting is transaction-local ({@code set_config(..., true)}, like {@code SET LOCAL}), so it
 * never leaks to the next user of a pooled connection. Without a client context it is set to an
 * empty string, so client tables return no rows and reject writes.
 */
public class ClientScopedJpaTransactionManager extends JpaTransactionManager {

    static final String SET_CLIENT_SQL = "select set_config('app.client_id', :clientId, true)";

    public ClientScopedJpaTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        String clientId = ClientContext.currentIfPresent().map(ClientId::toString).orElse("");
        EntityManagerHolder holder =
                (EntityManagerHolder) TransactionSynchronizationManager.getResource(obtainEntityManagerFactory());
        holder.getEntityManager()
                .createNativeQuery(SET_CLIENT_SQL)
                .setParameter("clientId", clientId)
                .getSingleResult();
    }
}
