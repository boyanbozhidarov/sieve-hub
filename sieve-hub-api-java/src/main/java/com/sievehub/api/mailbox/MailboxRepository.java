package com.sievehub.api.mailbox;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Every query is also filtered by client id. Row-level security enforces the same in the database;
 * this is the second, independent layer.
 */
@Repository
public interface MailboxRepository extends JpaRepository<Mailbox, UUID> {

    List<Mailbox> findAllByClientIdOrderByCreatedAtAsc(UUID clientId);

    Optional<Mailbox> findByIdAndClientId(UUID id, UUID clientId);
}
