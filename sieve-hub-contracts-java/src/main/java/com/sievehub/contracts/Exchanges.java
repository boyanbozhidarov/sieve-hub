package com.sievehub.contracts;

/**
 * Topic exchanges, one per producing service. The routing key is the message type
 * ({@link MessageTypeEnum#routingKey()}).
 */
public final class Exchanges {

    public static final String API = "sieve.api";

    private Exchanges() {
    }
}
