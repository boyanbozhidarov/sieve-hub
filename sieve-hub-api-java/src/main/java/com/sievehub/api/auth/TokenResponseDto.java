package com.sievehub.api.auth;

import java.time.Instant;

public record TokenResponseDto(String accessToken, String tokenType, Instant expiresAt) {
}
