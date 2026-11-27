package com.sievehub.classifier.domain;

import java.util.List;

/**
 * Result of classifying a set of messages. Every input message appears in exactly one list.
 * Pending messages were not decided and must be retried later.
 */
public record ClassificationOutcome(
        List<Classification> classified,
        List<Skipped> skipped,
        List<Pending> pending) {

    public ClassificationOutcome {
        classified = List.copyOf(classified);
        skipped = List.copyOf(skipped);
        pending = List.copyOf(pending);
    }

    public record Skipped(String messageId, SkipReasonEnum reason) {
    }

    public record Pending(String messageId, PendingReasonEnum reason) {
    }
}
