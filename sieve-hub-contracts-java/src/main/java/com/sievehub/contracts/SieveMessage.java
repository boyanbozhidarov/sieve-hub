package com.sievehub.contracts;

import java.time.Instant;
import java.util.UUID;

/**
 * A command or event exchanged through RabbitMQ. Messages carry ids only, never mail content,
 * tokens or passwords.
 *
 * <p>The JSON body is the message record itself. Type and schema version travel as AMQP
 * metadata (see {@link MessageTypeEnum} and {@link MessageHeaders}).
 */
public interface SieveMessage {

    /** Idempotency key: a consumer processes a message with the same id at most once. */
    UUID messageId();

    /** The client the message belongs to. Consumers run the message in this client's context. */
    UUID clientId();

    Instant occurredAt();
}
