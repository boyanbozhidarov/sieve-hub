package com.sievehub.classifier.exception;

/** Thrown when messages of more than one client are passed for classification together. */
public class MixedClientBatchException extends RuntimeException {

    public MixedClientBatchException() {
        super("Messages of more than one client cannot be classified together");
    }
}
