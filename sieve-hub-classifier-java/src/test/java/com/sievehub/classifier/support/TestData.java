package com.sievehub.classifier.support;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.model.dto.ClassificationProfile;
import com.sievehub.classifier.model.dto.MailMessage;
import com.sievehub.classifier.model.dto.ThreadContext;
import com.sievehub.classifier.model.enums.FolderRoleEnum;

public final class TestData {

    public static final UUID CLIENT_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    public static final UUID CLIENT_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    public static final UUID MAILBOX = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-27T09:00:00Z"), ZoneOffset.UTC);
    public static final ClassificationProfile PROFILE =
            new ClassificationProfile(List.of("@jdoe"), List.of("mentioned you"), "");

    private TestData() {
    }

    public static ClassifierProperties properties(int batchSize, int maxToolCalls) {
        return new ClassifierProperties(
                new ClassifierProperties.Llm("http://localhost:1/v1", "key", "test-model",
                        Duration.ofSeconds(5), 0, false,
                        new ClassifierProperties.Price(new BigDecimal("1.00"), new BigDecimal("2.00"))),
                batchSize, 50, 200, maxToolCalls, 120);
    }

    public static MailMessage message(String id) {
        return message(id, CLIENT_A, ThreadContext.NONE);
    }

    public static MailMessage message(String id, UUID clientId, ThreadContext threadContext) {
        return new MailMessage(id, clientId, MAILBOX, FolderRoleEnum.INBOX, "Shop <shop@example.com>",
                "user@example.com", "Subject " + id, OffsetDateTime.parse("2026-11-26T10:00:00Z"),
                "Body of " + id, threadContext);
    }
}
