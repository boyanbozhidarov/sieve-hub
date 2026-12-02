package com.sievehub.isolation.config;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param vault connection to the Vault that holds the client keys
 */
@Validated
@ConfigurationProperties("sieve.isolation")
public record ClientIsolationProperties(@Valid @NotNull Vault vault) {

    /**
     * @param token        Vault token with transit permissions for {@code <keyPrefix>*} keys
     * @param transitMount path where the transit secrets engine is mounted
     * @param keyPrefix    prefix of the per-client key names, followed by the client id
     */
    public record Vault(
            @NotNull URI uri,
            @NotBlank String token,
            @NotBlank String transitMount,
            @NotBlank String keyPrefix) {
    }
}
