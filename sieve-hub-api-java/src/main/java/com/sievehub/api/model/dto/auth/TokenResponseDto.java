package com.sievehub.api.model.dto.auth;

import java.time.Instant;

public record TokenResponseDto(String accessToken, String tokenType, Instant expiresAt) {
}
