package com.sievehub.classifier.domain;

public enum PendingReasonEnum {
    /** The model call failed (timeout, connection, provider error). */
    MODEL_ERROR,
    /** The model kept answering with output that violates the verdict contract. */
    INVALID_OUTPUT,
    /** The model answered, but returned no verdict for this message. */
    MISSING_VERDICT
}
