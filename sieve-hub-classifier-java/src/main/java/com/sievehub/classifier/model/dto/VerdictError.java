package com.sievehub.classifier.model.dto;

import com.sievehub.classifier.model.enums.VerdictErrorEnum;

/**
 * @param kind safe to log
 * @param text for the corrective reprompt only: it may echo (sanitized) model output, so it is never logged
 */
public record VerdictError(VerdictErrorEnum kind, String text) {
}
