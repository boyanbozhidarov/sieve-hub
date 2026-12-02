package com.sievehub.api.config;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param registrationEnabled whether {@code POST /api/auth/register} exists; off by default
 */
@Validated
@ConfigurationProperties("sieve.api")
public record ApiProperties(boolean registrationEnabled, @Valid @NotNull Jwt jwt, @Valid @NotNull Outbox outbox) {

    /**
     * @param secret base64-encoded HMAC key, at least 32 bytes
     * @param ttl    lifetime of an access token
     */
    public record Jwt(@NotBlank String secret, @NotNull Duration ttl, @NotBlank String issuer) {
    }

    /**
     * @param pollInterval   pause between two relay runs
     * @param batchSize      messages published per relay run
     * @param confirmTimeout how long the relay waits for the broker's publisher confirms
     */
    public record Outbox(@NotNull Duration pollInterval, @Positive int batchSize, @NotNull Duration confirmTimeout) {
    }
}
