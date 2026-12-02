package com.sievehub.classifier.exception;

/** The model provider could not be reached or answered with an error. */
public class ModelCallException extends RuntimeException {

    public ModelCallException(Throwable cause) {
        super("Model call failed: " + cause.getClass().getSimpleName(), cause);
    }
}
