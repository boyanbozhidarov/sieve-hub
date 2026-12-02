package com.sievehub.api.model.dto.client;

import java.time.Instant;
import java.util.UUID;

public record ClientResponseDto(UUID id, String username, Instant createdAt) {
}
