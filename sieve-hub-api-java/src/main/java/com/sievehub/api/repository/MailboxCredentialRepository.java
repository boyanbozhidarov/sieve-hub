package com.sievehub.api.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.sievehub.api.model.entity.MailboxCredentialEntity;

@Repository
public interface MailboxCredentialRepository extends JpaRepository<MailboxCredentialEntity, UUID> {
}
