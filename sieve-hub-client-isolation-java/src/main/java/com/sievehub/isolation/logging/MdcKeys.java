package com.sievehub.isolation.logging;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The only MDC keys Sieve Hub services use. In ECS JSON logs each one is a top-level field, so the
 * names are part of the log format: renaming one breaks every search and dashboard built on it.
 * MDC values are ids only, never content or secrets.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MdcKeys {

    /** Id of the HTTP request, taken from a valid {@code X-Request-Id} header or generated. */
    public static final String REQUEST_ID = "requestId";
    /** Set and restored by {@code ClientContext.runAs}. */
    public static final String CLIENT_ID = "clientId";
    /** The {@code messageId} of the message being consumed. */
    public static final String MESSAGE_ID = "messageId";
    public static final String MAILBOX_ID = "mailboxId";
    /** Type of the message being consumed, equal to its routing key. */
    public static final String MESSAGE_TYPE = "messageType";
}
