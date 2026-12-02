package com.sievehub.contracts;

/** AMQP headers set on every message, in addition to the {@code message-id}, {@code type} and {@code timestamp} properties. */
public final class MessageHeaders {

    public static final String SCHEMA_VERSION = "schema-version";

    private MessageHeaders() {
    }
}
