package com.sievehub.isolation.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.logging.MdcKeys;
import com.sievehub.isolation.model.ClientId;
import com.sievehub.isolation.support.IsolationContainers;
import com.sievehub.isolation.support.IsolationTestApplication;
import com.sievehub.isolation.support.LogCapture;
import com.sievehub.isolation.support.TestAuditTable;

@SpringBootTest(classes = IsolationTestApplication.class,
        properties = "sieve.isolation.audit.table=" + TestAuditTable.NAME)
@Import(IsolationContainers.class)
class AccessDeniedAuditIntegrationTest {

    private static final ClientId CLIENT = new ClientId(UUID.randomUUID());

    @Autowired
    private AccessDeniedAudit audit;
    @Autowired
    private JdbcClient jdbcClient;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void table() {
        TestAuditTable.create(jdbcClient);
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void record_survivesRollbackOfTheDeniedOperation() {
        UUID mailboxId = UUID.randomUUID();
        MDC.put(MdcKeys.REQUEST_ID, "req-42");
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);

        try (LogCapture logs = LogCapture.start()) {
            ClientContext.runAs(CLIENT, () -> readOnly.executeWithoutResult(status -> {
                audit.record(AuditResourceTypeEnum.MAILBOX, mailboxId);
                status.setRollbackOnly();
            }));

            assertThat(logs.events(event -> LogCapture.hasKeyValue(event, "event.action", "access_denied"))).hasSize(1);
        }

        List<Map<String, Object>> rows = TestAuditTable.rowsFor(jdbcClient, mailboxId);
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.get("client_id")).isEqualTo(CLIENT.value());
            assertThat(row.get("event_type")).isEqualTo("ACCESS_DENIED");
            assertThat(row.get("resource_type")).isEqualTo("MAILBOX");
            assertThat(row.get("request_id")).isEqualTo("req-42");
            assertThat(row.get("message_id")).isNull();
        });
    }
}
