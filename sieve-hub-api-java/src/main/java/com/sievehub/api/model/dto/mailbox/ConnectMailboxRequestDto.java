package com.sievehub.api.model.dto.mailbox;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An existing generic IMAP mailbox to connect, with its app password. There is deliberately no client
 * field: the owner is always the authenticated client.
 */
public record ConnectMailboxRequestDto(
        @NotBlank @Size(max = 100) String displayName,
        @NotBlank @Size(max = 255) @Pattern(regexp = "[A-Za-z0-9.-]+") String host,
        @Min(1) @Max(65535) int port,
        @NotBlank @Size(max = 255) String username,
        @NotBlank @Size(max = 500) String appPassword) {

    @Override
    public String toString() {
        return "ConnectMailboxRequestDto[displayName=" + displayName + ", host=" + host + ", port=" + port
                + ", username=" + username + ", appPassword=***]";
    }
}
