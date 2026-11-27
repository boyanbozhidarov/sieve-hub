package com.sievehub.api.mailbox;

import java.time.Instant;
import java.util.UUID;

public record MailboxResponseDto(
        UUID id,
        String displayName,
        MailboxProviderEnum provider,
        String host,
        int port,
        String username,
        Instant createdAt) {
}
