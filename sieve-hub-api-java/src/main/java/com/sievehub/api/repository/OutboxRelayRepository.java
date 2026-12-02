package com.sievehub.api.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * Reads unpublished outbox messages of all clients through the {@code api.outbox_claim} and
 * {@code api.outbox_mark_published} security definer functions (the outbox table itself is
 * protected by row-level security). Both must run in the same transaction: the claimed rows stay
 * locked until it ends.
 */
@Repository
@RequiredArgsConstructor
public class OutboxRelayRepository {

    private final JdbcClient jdbcClient;

    public List<PendingMessage> claim(int limit) {
        return jdbcClient.sql("select id, message_type, schema_version, payload, occurred_at from api.outbox_claim(:limit)")
                .param("limit", limit)
                .query((rs, rowNum) -> new PendingMessage(rs.getObject("id", UUID.class), rs.getString("message_type"),
                        rs.getInt("schema_version"), rs.getString("payload"),
                        rs.getTimestamp("occurred_at").toInstant()))
                .list();
    }

    public void markPublished(List<UUID> ids, Instant publishedAt) {
        jdbcClient.sql("select api.outbox_mark_published(:ids, :publishedAt)")
                .param("ids", ids.toArray(UUID[]::new))
                .param("publishedAt", Timestamp.from(publishedAt))
                .query((rs, rowNum) -> rowNum)
                .list();
    }

    public record PendingMessage(UUID id, String messageType, int schemaVersion, String payload, Instant occurredAt) {
    }
}
