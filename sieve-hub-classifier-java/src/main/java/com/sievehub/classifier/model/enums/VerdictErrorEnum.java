package com.sievehub.classifier.model.enums;

/** Kinds of verdict contract violations. Only the kind is logged; the text goes back to the model. */
public enum VerdictErrorEnum {
    INVALID_JSON,
    NO_ITEMS,
    NO_ID,
    UNKNOWN_ID,
    DUPLICATE_ID,
    INVALID_CATEGORY,
    INVALID_PRIORITY,
    EMPTY_REASON,
    REASON_TOO_LONG,
    PRIORITY_CATEGORY_MISMATCH
}
