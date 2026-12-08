package com.sievehub.isolation.audit;

import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.logging.MdcKeys;

import lombok.extern.slf4j.Slf4j;

/**
 * Records a denied attempt of the current client to reach another client's data (plan 2.10): one
 * row in the service's own {@code audit_event} table plus a WARN with {@code event=access_denied}.
 *
 * <p>The row is written in a new transaction, so it survives the rollback of the denied operation
 * and can be written from inside a read-only one. That transaction is client-scoped like any other:
 * the table's RLS policy sees the current client, which is also the row's {@code client_id}.
 * Request and message ids are taken from the MDC.
 */
@Slf4j
public class AccessDeniedAudit {

    static final String EVENT_TYPE = "ACCESS_DENIED";
    private static final Pattern QUALIFIED_TABLE = Pattern.compile("[a-z_]+\\.[a-z_]+");

    private final TransactionTemplate transactionTemplate;
    private final JdbcClient jdbcClient;
    private final String insertSql;

    /**
     * @param table schema-qualified table, e.g. {@code api.audit_event}; it is put into the SQL
     *              text, so only lowercase identifiers are accepted
     */
    public AccessDeniedAudit(PlatformTransactionManager transactionManager, JdbcClient jdbcClient, String table) {
        if (!QUALIFIED_TABLE.matcher(table).matches()) {
            throw new IllegalArgumentException("Audit table must be a schema-qualified lowercase name: " + table);
        }
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.jdbcClient = jdbcClient;
        this.insertSql = "insert into " + table
                + " (id, client_id, occurred_at, event_type, resource_type, resource_id, request_id, message_id)"
                + " values (:id, :clientId, now(), :eventType, :resourceType, :resourceId, :requestId, :messageId)";
    }

    /** @throws com.sievehub.isolation.exception.MissingClientContextException when no client is set */
    public void record(AuditResourceTypeEnum resourceType, UUID resourceId) {
        UUID clientId = ClientContext.current().value();
        String messageId = MDC.get(MdcKeys.MESSAGE_ID);
        transactionTemplate.executeWithoutResult(status -> jdbcClient.sql(insertSql)
                .param("id", UUID.randomUUID())
                .param("clientId", clientId)
                .param("eventType", EVENT_TYPE)
                .param("resourceType", resourceType.name())
                .param("resourceId", resourceId)
                .param("requestId", MDC.get(MdcKeys.REQUEST_ID))
                .param("messageId", toUuid(messageId))
                .update());
        log.atWarn()
                .addKeyValue("event.action", "access_denied")
                .addKeyValue("resourceType", resourceType.name())
                .addKeyValue("resourceId", resourceId)
                .log("Denied access to another client's resource");
    }

    private static @Nullable UUID toUuid(@Nullable String value) {
        return value == null ? null : UUID.fromString(value);
    }
}
