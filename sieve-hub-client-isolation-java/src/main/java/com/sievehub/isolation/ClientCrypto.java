package com.sievehub.isolation;

import org.springframework.vault.VaultException;
import org.springframework.vault.core.VaultTransitOperations;
import org.springframework.vault.support.VaultTransitKeyConfiguration;

import com.sievehub.isolation.exception.ClientCryptoException;
import com.sievehub.isolation.model.ClientId;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Encrypts client data with that client's own key in Vault Transit. Keys never leave Vault.
 *
 * <p>{@link #encrypt} and {@link #decrypt} always use the key of the client in {@link ClientContext};
 * there is deliberately no way to pass another client. Ciphertext of another client cannot be
 * decrypted: Vault rejects it and a {@link ClientCryptoException} is thrown. Failures are logged
 * with the key name and error type only, never with plaintext or ciphertext.
 */
@Slf4j
@RequiredArgsConstructor
public class ClientCrypto {

    private final VaultTransitOperations transit;
    private final String keyPrefix;

    /** @throws MissingClientContextException when no client is set */
    public String encrypt(String plaintext) {
        String keyName = currentKeyName();
        try {
            return transit.encrypt(keyName, plaintext);
        } catch (VaultException e) {
            logFailure("encrypt", keyName, e);
            throw new ClientCryptoException("Encryption failed", e);
        }
    }

    /** @throws MissingClientContextException when no client is set */
    public String decrypt(String ciphertext) {
        String keyName = currentKeyName();
        try {
            return transit.decrypt(keyName, ciphertext);
        } catch (VaultException e) {
            logFailure("decrypt", keyName, e);
            throw new ClientCryptoException("Decryption failed", e);
        }
    }

    /** Creates the key of a new client. Must be called before anything is encrypted for it. */
    public void createClientKey(ClientId clientId) {
        String keyName = keyName(clientId);
        try {
            transit.createKey(keyName);
        } catch (VaultException e) {
            logFailure("createKey", keyName, e);
            throw e;
        }
    }

    /**
     * Deletes the client's key. Everything ever encrypted for the client becomes unreadable
     * (crypto-shredding); this cannot be undone.
     */
    public void destroyClientKey(ClientId clientId) {
        String keyName = keyName(clientId);
        try {
            transit.configureKey(keyName, VaultTransitKeyConfiguration.builder().deletionAllowed(true).build());
            transit.deleteKey(keyName);
        } catch (VaultException e) {
            logFailure("destroyKey", keyName, e);
            throw e;
        }
    }

    private static void logFailure(String operation, String keyName, VaultException e) {
        log.atWarn()
                .addKeyValue("operation", operation)
                .addKeyValue("keyName", keyName)
                .addKeyValue("errorType", e.getClass().getSimpleName())
                .log("Vault Transit operation failed");
    }

    private String currentKeyName() {
        return keyName(ClientContext.current());
    }

    private String keyName(ClientId clientId) {
        return keyPrefix + clientId;
    }
}
