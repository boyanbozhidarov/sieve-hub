package com.sievehub.api.model.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequestDto(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Size(max = 128) String password) {
}
