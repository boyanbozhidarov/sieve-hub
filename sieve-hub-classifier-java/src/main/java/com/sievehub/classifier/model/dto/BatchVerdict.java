package com.sievehub.classifier.model.dto;

import java.util.Map;
import java.util.Set;

/**
 * Validated model answer for one batch.
 *
 * @param verdicts   verdicts keyed by batch item id
 * @param missingIds batch item ids the model returned no verdict for
 */
public record BatchVerdict(Map<String, ItemVerdict> verdicts, Set<String> missingIds) {

    public BatchVerdict {
        verdicts = Map.copyOf(verdicts);
        missingIds = Set.copyOf(missingIds);
    }
}
