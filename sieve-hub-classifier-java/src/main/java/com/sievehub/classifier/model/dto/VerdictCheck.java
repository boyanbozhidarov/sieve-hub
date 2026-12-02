package com.sievehub.classifier.model.dto;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Result of validating one model answer against its batch.
 *
 * @param verdicts   valid verdicts keyed by batch item id
 * @param errors     contract violations; safe to send back to the model (they contain no mail content)
 * @param missingIds batch item ids with neither a valid nor an invalid item in the answer
 */
public record VerdictCheck(Map<String, ItemVerdict> verdicts, List<String> errors, Set<String> missingIds) {

    public VerdictCheck {
        verdicts = Map.copyOf(verdicts);
        errors = List.copyOf(errors);
        missingIds = Set.copyOf(missingIds);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public boolean needsCorrection() {
        return hasErrors() || !missingIds.isEmpty();
    }
}
