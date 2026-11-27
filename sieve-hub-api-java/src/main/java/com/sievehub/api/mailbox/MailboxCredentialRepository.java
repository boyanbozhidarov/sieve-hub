package com.sievehub.api.mailbox;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MailboxCredentialRepository extends JpaRepository<MailboxCredential, UUID> {
}
