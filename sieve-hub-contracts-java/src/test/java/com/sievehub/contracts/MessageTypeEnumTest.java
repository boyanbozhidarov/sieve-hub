package com.sievehub.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.sievehub.contracts.api.MailboxConnected;

class MessageTypeEnumTest {

    @Test
    void forPayload_findsTheTypeOfAMessageClass() {
        assertThat(MessageTypeEnum.forPayload(MailboxConnected.class)).isEqualTo(MessageTypeEnum.MAILBOX_CONNECTED);
    }

    @Test
    void routingKeysAndPayloadTypesAreUnique() {
        MessageTypeEnum[] types = MessageTypeEnum.values();

        assertThat(Arrays.stream(types).map(MessageTypeEnum::routingKey).distinct()).hasSize(types.length);
        assertThat(Arrays.stream(types).map(MessageTypeEnum::payloadType).distinct()).hasSize(types.length);
    }
}
