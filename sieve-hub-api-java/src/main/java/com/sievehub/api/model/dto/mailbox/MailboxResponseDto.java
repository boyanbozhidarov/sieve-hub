package com.sievehub.api.model.dto.mailbox;

import java.time.Instant;
import java.util.UUID;

import com.sievehub.api.model.enums.MailboxProviderEnum;

public record MailboxResponseDto(
        UUID id,
        String displayName,
        MailboxProviderEnum provider,
        String host,
        int port,
        String username,
        Instant createdAt) {
}
