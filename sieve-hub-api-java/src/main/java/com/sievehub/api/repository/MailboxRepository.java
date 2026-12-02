package com.sievehub.api.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.sievehub.api.model.entity.MailboxEntity;

/**
 * Every query is also filtered by client id. Row-level security enforces the same in the database;
 * this is the second, independent layer.
 */
@Repository
public interface MailboxRepository extends JpaRepository<MailboxEntity, UUID> {

    List<MailboxEntity> findAllByClientIdOrderByCreatedAtAsc(UUID clientId);

    Optional<MailboxEntity> findByIdAndClientId(UUID id, UUID clientId);
}
