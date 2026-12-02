package com.sievehub.api.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * Finds login data before a client context exists, through the {@code api.find_login} security
 * definer function (the client table itself is protected by row-level security).
 */
@Repository
@RequiredArgsConstructor
public class LoginLookupRepository {

    private final JdbcClient jdbcClient;

    public Optional<LoginRecord> findByUsername(String username) {
        return jdbcClient.sql("select id, password_hash from api.find_login(:username)")
                .param("username", username)
                .query((rs, rowNum) -> new LoginRecord(rs.getObject("id", UUID.class), rs.getString("password_hash")))
                .optional();
    }

    public record LoginRecord(UUID clientId, String passwordHash) {
    }
}
