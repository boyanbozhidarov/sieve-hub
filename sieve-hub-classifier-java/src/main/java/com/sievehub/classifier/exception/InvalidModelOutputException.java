package com.sievehub.classifier.exception;

import java.util.Map;

import com.sievehub.classifier.model.enums.VerdictErrorEnum;

/**
 * The model answer still violated the verdict contract after the corrective retry. Carries only the
 * error kinds, never model-produced text, so the message is safe to log.
 */
public class InvalidModelOutputException extends RuntimeException {

    private final Map<VerdictErrorEnum, Integer> errorCounts;

    public InvalidModelOutputException(Map<VerdictErrorEnum, Integer> errorCounts) {
        super("Model output rejected after retry: " + errorCounts);
        this.errorCounts = Map.copyOf(errorCounts);
    }

    public Map<VerdictErrorEnum, Integer> errorCounts() {
        return errorCounts;
    }
}
