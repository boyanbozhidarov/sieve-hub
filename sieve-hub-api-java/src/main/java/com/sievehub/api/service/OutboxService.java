package com.sievehub.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sievehub.api.model.entity.OutboxMessageEntity;
import com.sievehub.api.repository.OutboxMessageRepository;
import com.sievehub.contracts.MessageTypeEnum;
import com.sievehub.contracts.SieveMessage;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/** Writes messages to the transactional outbox; {@link OutboxRelayService} publishes them. */
@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxMessageRepository outboxMessageRepository;
    private final JsonMapper jsonMapper;

    /**
     * Stores the message in the caller's transaction, so it is published exactly when the data change
     * commits. Row-level security only accepts messages of the client in the current context.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(SieveMessage message) {
        MessageTypeEnum type = MessageTypeEnum.forPayload(message.getClass());
        outboxMessageRepository.save(new OutboxMessageEntity(message.messageId(), message.clientId(),
                type.routingKey(), type.schemaVersion(), jsonMapper.writeValueAsString(message),
                message.occurredAt(), null));
    }
}
