package com.sievehub.api.model.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The mailbox secret (IMAP app password), encrypted with the client's Vault key. Never returned by the API. */
@Entity
@Table(name = "mailbox_credential")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class MailboxCredentialEntity extends NewAwareEntity {

    @Id
    @Column(name = "mailbox_id")
    private UUID mailboxId;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "secret_ciphertext", nullable = false)
    private String secretCiphertext;

    @Override
    public UUID getId() {
        return mailboxId;
    }
}
