package com.sievehub.api.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sievehub.api.exception.custom.MailboxNotFoundException;
import com.sievehub.api.mapper.MailboxMapper;
import com.sievehub.api.model.dto.mailbox.ConnectMailboxRequestDto;
import com.sievehub.api.model.dto.mailbox.MailboxResponseDto;
import com.sievehub.api.model.entity.MailboxCredentialEntity;
import com.sievehub.api.model.entity.MailboxEntity;
import com.sievehub.api.repository.MailboxCredentialRepository;
import com.sievehub.api.repository.MailboxOwnershipRepository;
import com.sievehub.api.repository.MailboxRepository;
import com.sievehub.contracts.api.MailboxConnected;
import com.sievehub.contracts.api.MailboxDisconnected;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.ClientCrypto;
import com.sievehub.isolation.audit.AccessDeniedAudit;
import com.sievehub.isolation.audit.AuditResourceTypeEnum;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Mailboxes the client in {@link ClientContext} has connected for reading. Another client's mailbox
 * behaves as if it did not exist; the attempt is recorded in the access-denied audit log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailboxService {

    private final MailboxRepository mailboxRepository;
    private final MailboxCredentialRepository credentialRepository;
    private final MailboxOwnershipRepository ownershipRepository;
    private final AccessDeniedAudit accessDeniedAudit;
    private final ClientCrypto clientCrypto;
    private final MailboxMapper mailboxMapper;
    private final OutboxService outboxService;
    private final Clock clock;

    /**
     * Stores the mailbox settings and the encrypted app password, and publishes {@link MailboxConnected}
     * through the outbox in the same transaction.
     */
    @Transactional
    public MailboxResponseDto connect(ConnectMailboxRequestDto request) {
        UUID clientId = ClientContext.current().value();
        MailboxEntity mailbox = mailboxMapper.toEntity(request, UUID.randomUUID(), clientId, clock.instant());
        mailboxRepository.save(mailbox);
        credentialRepository.save(
                new MailboxCredentialEntity(mailbox.getId(), clientId, clientCrypto.encrypt(request.appPassword())));
        outboxService.enqueue(new MailboxConnected(UUID.randomUUID(), clientId, clock.instant(), mailbox.getId()));
        log.atInfo().addKeyValue("mailboxId", mailbox.getId()).log("Mailbox connected");
        return mailboxMapper.toResponseDto(mailbox);
    }

    @Transactional(readOnly = true)
    public List<MailboxResponseDto> listConnected() {
        return mailboxMapper.toResponseDtos(
                mailboxRepository.findAllByClientIdOrderByCreatedAtAsc(ClientContext.current().value()));
    }

    /** @throws MailboxNotFoundException when the mailbox is missing or not the current client's */
    @Transactional(readOnly = true)
    public MailboxResponseDto getConnected(UUID mailboxId) {
        return mailboxMapper.toResponseDto(findOwned(mailboxId));
    }

    /**
     * Deletes the mailbox and its credential (database cascade) and publishes
     * {@link MailboxDisconnected} through the outbox, in the same transaction.
     *
     * @throws MailboxNotFoundException when the mailbox is missing or not the current client's
     */
    @Transactional
    public void disconnect(UUID mailboxId) {
        MailboxEntity mailbox = findOwned(mailboxId);
        mailboxRepository.delete(mailbox);
        outboxService.enqueue(
                new MailboxDisconnected(UUID.randomUUID(), mailbox.getClientId(), clock.instant(), mailbox.getId()));
        log.atInfo().addKeyValue("mailboxId", mailbox.getId()).log("Mailbox disconnected");
    }

    /**
     * The audit row is written in its own transaction, so it survives the rollback that the
     * exception causes. A foreign id therefore answers a little slower than a missing one; ids are
     * random UUIDs, so this does not help to find other clients' mailboxes.
     */
    private MailboxEntity findOwned(UUID mailboxId) {
        return mailboxRepository.findByIdAndClientId(mailboxId, ClientContext.current().value())
                .orElseThrow(() -> {
                    if (ownershipRepository.isOwnedByAnotherClient(mailboxId)) {
                        accessDeniedAudit.record(AuditResourceTypeEnum.MAILBOX, mailboxId);
                    }
                    return new MailboxNotFoundException(mailboxId);
                });
    }
}
