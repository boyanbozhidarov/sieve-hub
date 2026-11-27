package com.sievehub.api.config;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param registrationEnabled whether {@code POST /api/auth/register} exists; off by default
 */
@Validated
@ConfigurationProperties("sieve.api")
public record ApiProperties(boolean registrationEnabled, @Valid @NotNull Jwt jwt) {

    /**
     * @param secret base64-encoded HMAC key, at least 32 bytes
     * @param ttl    lifetime of an access token
     */
    public record Jwt(@NotBlank String secret, @NotNull Duration ttl, @NotBlank String issuer) {
    }
}
