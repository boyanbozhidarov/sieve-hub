package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import com.sievehub.api.support.AbstractApiIntegrationTest;
import com.sievehub.contracts.MessageHeaders;
import com.sievehub.contracts.MessageTypeEnum;

import tools.jackson.databind.JsonNode;

/** Mailbox changes reach RabbitMQ through the outbox, as ids-only messages. */
class MailboxEventsTest extends AbstractApiIntegrationTest {

    private static final long RECEIVE_TIMEOUT_MS = 10_000;

    @Autowired
    private AmqpAdmin amqpAdmin;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private TopicExchange apiExchange;

    private Queue queue;

    @BeforeEach
    void bindQueue() {
        // Not auto-delete: the queue would disappear when the first receive() cancels its consumer.
        // Durable, because RabbitMQ 4 rejects transient non-exclusive queues.
        queue = new Queue("test.mailbox-events." + UUID.randomUUID(), true, false, false);
        amqpAdmin.declareQueue(queue);
        for (MessageTypeEnum type : MessageTypeEnum.values()) {
            Binding binding = BindingBuilder.bind(queue).to(apiExchange).with(type.routingKey());
            amqpAdmin.declareBinding(binding);
        }
    }

    @AfterEach
    void deleteQueue() {
        amqpAdmin.deleteQueue(queue.getName());
    }

    @Test
    void createAndDeleteMailbox_publishConnectedAndDisconnected() throws Exception {
        TestClient client = newClient();
        UUID mailbox = connectMailbox(client, "app-password-123");

        Message connected = receive(MessageTypeEnum.MAILBOX_CONNECTED, mailbox);
        assertMessage(connected, MessageTypeEnum.MAILBOX_CONNECTED, client.id(), mailbox);

        mockMvc.perform(delete("/api/mailboxes/" + mailbox)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + client.token()))
                .andExpect(status().isNoContent());

        Message disconnected = receive(MessageTypeEnum.MAILBOX_DISCONNECTED, mailbox);
        assertMessage(disconnected, MessageTypeEnum.MAILBOX_DISCONNECTED, client.id(), mailbox);
        assertThat(disconnected.getMessageProperties().getMessageId())
                .isNotEqualTo(connected.getMessageProperties().getMessageId());
    }

    @Test
    void messagesCarryIdsOnly() throws Exception {
        TestClient client = newClient();
        UUID mailbox = connectMailbox(client, "app-password-123");

        String body = new String(receive(MessageTypeEnum.MAILBOX_CONNECTED, mailbox).getBody(), StandardCharsets.UTF_8);

        assertThat(body).doesNotContain("app-password-123", "vault:", "imap.example.com", client.username());
    }

    /** Skips messages that other tests left in the outbox. */
    private Message receive(MessageTypeEnum type, UUID mailboxId) {
        long deadline = System.currentTimeMillis() + RECEIVE_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            Message message = rabbitTemplate.receive(queue.getName(), deadline - System.currentTimeMillis());
            if (message != null && type.routingKey().equals(message.getMessageProperties().getType())
                    && jsonMapper.readTree(message.getBody()).get("mailboxId").stringValue().equals(mailboxId.toString())) {
                return message;
            }
        }
        throw new AssertionError(type.routingKey() + " for mailbox " + mailboxId + " not received within "
                + RECEIVE_TIMEOUT_MS + " ms");
    }

    private void assertMessage(Message message, MessageTypeEnum type, UUID clientId, UUID mailboxId) {
        var properties = message.getMessageProperties();
        assertThat(properties.getType()).isEqualTo(type.routingKey());
        assertThat(properties.getReceivedRoutingKey()).isEqualTo(type.routingKey());
        assertThat((Integer) properties.getHeader(MessageHeaders.SCHEMA_VERSION)).isEqualTo(type.schemaVersion());
        assertThat(properties.getTimestamp()).isNotNull();

        JsonNode body = jsonMapper.readTree(message.getBody());
        assertThat(body.get("messageId").stringValue()).isEqualTo(properties.getMessageId());
        assertThat(body.get("clientId").stringValue()).isEqualTo(clientId.toString());
        assertThat(body.get("mailboxId").stringValue()).isEqualTo(mailboxId.toString());
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("messageId", "clientId", "occurredAt", "mailboxId");
        assertThat(jsonMapper.treeToValue(body, type.payloadType())).isNotNull();
    }
}
