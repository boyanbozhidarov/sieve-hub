package com.sievehub.api.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.sievehub.api.model.entity.OutboxMessageEntity;

/** Insert only: the application role has no SELECT on the outbox. */
@Repository
public interface OutboxMessageRepository extends JpaRepository<OutboxMessageEntity, UUID> {
}
