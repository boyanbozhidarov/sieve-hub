package com.sievehub.isolation;

/** Encryption or decryption with the client's key failed (also: ciphertext of another client). */
public class ClientCryptoException extends RuntimeException {

    public ClientCryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
