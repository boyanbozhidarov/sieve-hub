package com.sievehub.api.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Date;
import java.util.List;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.api.config.ApiProperties;
import com.sievehub.api.repository.OutboxRelayRepository;
import com.sievehub.api.repository.OutboxRelayRepository.PendingMessage;
import com.sievehub.contracts.Exchanges;
import com.sievehub.contracts.MessageHeaders;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Publishes outbox messages to the {@code sieve.api} exchange. Delivery is at-least-once: messages
 * are marked as published only after the broker confirmed them, and a failure rolls the batch back
 * so the next run publishes it again. Several instances are safe (rows are claimed with
 * {@code FOR UPDATE SKIP LOCKED}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxRelayService {

    private final OutboxRelayRepository relayRepository;
    private final RabbitOperations rabbitOperations;
    private final TransactionTemplate transactionTemplate;
    private final ApiProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${sieve.api.outbox.poll-interval}")
    public void relay() {
        try {
            int published;
            do {
                published = publishBatch();
                if (published > 0) {
                    log.atDebug().addKeyValue("count", published).log("Published outbox messages");
                }
            } while (published == properties.outbox().batchSize());
        } catch (RuntimeException e) {
            // Runs every poll interval while the broker or the database is down: no stack trace
            // unless DEBUG is on, so an outage does not flood the log.
            log.atWarn().addKeyValue("errorType", e.getClass().getSimpleName())
                    .log("Publishing outbox messages failed, retrying in the next run");
            log.debug("Outbox relay failure", e);
        }
    }

    /** @return the number of published messages */
    int publishBatch() {
        Integer published = transactionTemplate.execute(status -> {
            List<PendingMessage> pending = relayRepository.claim(properties.outbox().batchSize());
            if (pending.isEmpty()) {
                return 0;
            }
            rabbitOperations.invoke(operations -> {
                pending.forEach(message -> operations.send(Exchanges.API, message.messageType(), toAmqp(message)));
                operations.waitForConfirmsOrDie(properties.outbox().confirmTimeout().toMillis());
                return null;
            });
            relayRepository.markPublished(pending.stream().map(PendingMessage::id).toList(), clock.instant());
            return pending.size();
        });
        return published;
    }

    private static Message toAmqp(PendingMessage message) {
        return MessageBuilder.withBody(message.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(message.id().toString())
                .setType(message.messageType())
                .setTimestamp(Date.from(message.occurredAt()))
                .setHeader(MessageHeaders.SCHEMA_VERSION, message.schemaVersion())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }
}
