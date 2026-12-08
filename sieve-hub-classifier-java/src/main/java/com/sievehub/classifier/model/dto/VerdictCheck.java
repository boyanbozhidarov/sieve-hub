package com.sievehub.classifier.model.dto;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sievehub.classifier.model.enums.VerdictErrorEnum;

/**
 * Result of validating one model answer against its batch.
 *
 * @param verdicts   valid verdicts keyed by batch item id
 * @param errors     contract violations; their texts are safe to send back to the model (they contain
 *                   no mail content), logs get {@link #errorCounts()} only
 * @param missingIds batch item ids with neither a valid nor an invalid item in the answer
 */
public record VerdictCheck(Map<String, ItemVerdict> verdicts, List<VerdictError> errors, Set<String> missingIds) {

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

    /** Number of errors per kind, in enum order. */
    public Map<VerdictErrorEnum, Integer> errorCounts() {
        Map<VerdictErrorEnum, Integer> counts = new EnumMap<>(VerdictErrorEnum.class);
        errors.forEach(error -> counts.merge(error.kind(), 1, Integer::sum));
        return counts;
    }
}
