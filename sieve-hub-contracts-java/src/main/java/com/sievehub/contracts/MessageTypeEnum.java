package com.sievehub.contracts;

import java.util.Arrays;

import com.sievehub.contracts.api.MailboxConnected;
import com.sievehub.contracts.api.MailboxDisconnected;

/**
 * Every message type with its routing key (= AMQP {@code type} property) and schema version.
 * A breaking change of a payload creates a new schema version.
 */
public enum MessageTypeEnum {

    MAILBOX_CONNECTED("MailboxConnected", 1, MailboxConnected.class),
    MAILBOX_DISCONNECTED("MailboxDisconnected", 1, MailboxDisconnected.class);

    private final String routingKey;
    private final int schemaVersion;
    private final Class<? extends SieveMessage> payloadType;

    MessageTypeEnum(String routingKey, int schemaVersion, Class<? extends SieveMessage> payloadType) {
        this.routingKey = routingKey;
        this.schemaVersion = schemaVersion;
        this.payloadType = payloadType;
    }

    public String routingKey() {
        return routingKey;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public Class<? extends SieveMessage> payloadType() {
        return payloadType;
    }

    /** @throws IllegalArgumentException when the class is not a registered message */
    public static MessageTypeEnum forPayload(Class<? extends SieveMessage> payloadType) {
        return Arrays.stream(values())
                .filter(type -> type.payloadType == payloadType)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown message class " + payloadType.getName()));
    }
}
