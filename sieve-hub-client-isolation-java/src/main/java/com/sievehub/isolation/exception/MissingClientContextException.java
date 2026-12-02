package com.sievehub.isolation.exception;

import com.sievehub.isolation.ClientContext;

/** Client data was accessed outside {@link ClientContext#runAs}. */
public class MissingClientContextException extends RuntimeException {

    public MissingClientContextException() {
        super("No client context is set for the current thread");
    }
}
