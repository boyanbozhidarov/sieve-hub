package com.sievehub.api.service;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.api.exception.custom.UsernameTakenException;
import com.sievehub.api.mapper.ClientMapper;
import com.sievehub.api.model.dto.auth.RegisterRequestDto;
import com.sievehub.api.model.dto.client.ClientResponseDto;
import com.sievehub.api.model.entity.ClientEntity;
import com.sievehub.api.repository.ClientRepository;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.ClientCrypto;
import com.sievehub.isolation.model.ClientId;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Logs the outcome by client id only; the username and the password are never logged. */
@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final ClientRepository clientRepository;
    private final ClientCrypto clientCrypto;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final ClientMapper clientMapper;
    private final Clock clock;

    /**
     * Creates the client row and the client's Vault key in one transaction: if the key cannot be
     * created, the client is rolled back. The transaction runs in the new client's own context,
     * because row-level security only lets a client insert itself.
     *
     * @throws UsernameTakenException when the username exists
     */
    public ClientResponseDto register(RegisterRequestDto request) {
        ClientId clientId = new ClientId(UUID.randomUUID());
        ClientEntity client = clientMapper.toEntity(clientId.value(), request.username().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password()), clock.instant());
        ClientResponseDto registered;
        try {
            registered = ClientContext.runAs(clientId, () -> transactionTemplate.execute(status -> {
                clientRepository.saveAndFlush(client);
                clientCrypto.createClientKey(clientId);
                return clientMapper.toResponseDto(client);
            }));
        } catch (DataIntegrityViolationException e) {
            log.debug("Registration rejected: username taken");
            throw new UsernameTakenException();
        }
        log.atInfo().addKeyValue("clientId", clientId).log("Client registered");
        return registered;
    }
}
