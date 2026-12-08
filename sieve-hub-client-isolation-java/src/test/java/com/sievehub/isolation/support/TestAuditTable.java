package com.sievehub.isolation.support;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Stand-in for a service's {@code audit_event} table, without row-level security. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TestAuditTable {

    public static final String NAME = "test_audit.audit_event";

    public static void create(JdbcClient jdbcClient) {
        jdbcClient.sql("create schema if not exists test_audit").update();
        jdbcClient.sql("""
                create table if not exists test_audit.audit_event (
                    id            uuid primary key,
                    client_id     uuid        not null,
                    occurred_at   timestamptz not null,
                    event_type    text        not null,
                    resource_type text        not null,
                    resource_id   uuid        not null,
                    request_id    text,
                    message_id    uuid)""").update();
    }

    public static List<Map<String, Object>> rowsFor(JdbcClient jdbcClient, UUID resourceId) {
        return jdbcClient.sql("select * from test_audit.audit_event where resource_id = :id")
                .param("id", resourceId)
                .query()
                .listOfRows();
    }
}
