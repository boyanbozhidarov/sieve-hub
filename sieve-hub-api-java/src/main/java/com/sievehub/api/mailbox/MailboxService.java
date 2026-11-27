package com.sievehub.api.mailbox;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sievehub.api.mapper.MailboxMapper;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.ClientCrypto;

import lombok.RequiredArgsConstructor;

/** Mailboxes of the client in {@link ClientContext}. Another client's mailbox behaves as if it did not exist. */
@Service
@RequiredArgsConstructor
public class MailboxService {

    private final MailboxRepository mailboxRepository;
    private final MailboxCredentialRepository credentialRepository;
    private final ClientCrypto clientCrypto;
    private final MailboxMapper mailboxMapper;
    private final Clock clock;

    @Transactional
    public MailboxResponseDto create(CreateMailboxRequestDto request) {
        UUID clientId = ClientContext.current().value();
        Mailbox mailbox = mailboxMapper.toEntity(request, UUID.randomUUID(), clientId, clock.instant());
        mailboxRepository.save(mailbox);
        credentialRepository.save(
                new MailboxCredential(mailbox.getId(), clientId, clientCrypto.encrypt(request.appPassword())));
        return mailboxMapper.toResponseDto(mailbox);
    }

    @Transactional(readOnly = true)
    public List<MailboxResponseDto> list() {
        return mailboxMapper.toResponseDtos(
                mailboxRepository.findAllByClientIdOrderByCreatedAtAsc(ClientContext.current().value()));
    }

    /** @throws MailboxNotFoundException when the mailbox is missing or not the current client's */
    @Transactional(readOnly = true)
    public MailboxResponseDto get(UUID mailboxId) {
        return mailboxMapper.toResponseDto(findOwned(mailboxId));
    }

    /**
     * Deletes the mailbox and its credential (database cascade).
     *
     * @throws MailboxNotFoundException when the mailbox is missing or not the current client's
     */
    @Transactional
    public void delete(UUID mailboxId) {
        mailboxRepository.delete(findOwned(mailboxId));
    }

    private Mailbox findOwned(UUID mailboxId) {
        return mailboxRepository.findByIdAndClientId(mailboxId, ClientContext.current().value())
                .orElseThrow(() -> new MailboxNotFoundException(mailboxId));
    }
}
