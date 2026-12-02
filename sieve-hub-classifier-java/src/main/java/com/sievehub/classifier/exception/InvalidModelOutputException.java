package com.sievehub.classifier.exception;

import java.util.List;

/** The model answer still violated the verdict contract after the corrective retry. */
public class InvalidModelOutputException extends RuntimeException {

    public InvalidModelOutputException(List<String> errors) {
        super("Model output rejected after retry: " + String.join("; ", errors));
    }
}
