package com.sievehub.isolation.config;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param table schema-qualified table that receives access-denied events, e.g. {@code api.audit_event}
 */
@Validated
@ConfigurationProperties("sieve.isolation.audit")
public record AuditProperties(@NotBlank String table) {
}
