package com.sievehub.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.api.config.ApiProperties;
import com.sievehub.api.repository.OutboxRelayRepository;
import com.sievehub.api.repository.OutboxRelayRepository.PendingMessage;

class OutboxRelayServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private final OutboxRelayRepository relayRepository = mock(OutboxRelayRepository.class);
    private final RabbitOperations rabbitOperations = mock(RabbitOperations.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ApiProperties properties = new ApiProperties(false, null,
            new ApiProperties.Outbox(Duration.ofSeconds(1), 10, Duration.ofSeconds(5)));

    private OutboxRelayService relay;

    @BeforeEach
    void setUp() {
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        relay = new OutboxRelayService(relayRepository, rabbitOperations, transactionTemplate, properties,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void confirmedBatch_isMarkedPublished() {
        PendingMessage message = new PendingMessage(UUID.randomUUID(), "MailboxConnected", 1, "{}", NOW);
        when(relayRepository.claim(10)).thenReturn(List.of(message));

        assertThat(relay.publishBatch()).isOne();

        verify(relayRepository).markPublished(List.of(message.id()), NOW);
    }

    @Test
    void unconfirmedBatch_isNotMarkedPublished() {
        when(relayRepository.claim(10)).thenReturn(
                List.of(new PendingMessage(UUID.randomUUID(), "MailboxConnected", 1, "{}", NOW)));
        when(rabbitOperations.invoke(any())).thenThrow(new AmqpException("nack"));

        assertThatThrownBy(relay::publishBatch).isInstanceOf(AmqpException.class);

        verify(relayRepository, never()).markPublished(anyList(), any());
    }

    @Test
    void emptyOutbox_publishesNothing() {
        when(relayRepository.claim(10)).thenReturn(List.of());

        assertThat(relay.publishBatch()).isZero();

        verify(rabbitOperations, never()).invoke(any());
    }
}
