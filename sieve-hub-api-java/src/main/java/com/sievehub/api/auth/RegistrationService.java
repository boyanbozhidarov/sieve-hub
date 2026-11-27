package com.sievehub.api.auth;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.sievehub.api.client.Client;
import com.sievehub.api.client.ClientRepository;
import com.sievehub.api.client.ClientResponseDto;
import com.sievehub.api.mapper.ClientMapper;
import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.ClientCrypto;
import com.sievehub.isolation.ClientId;

import lombok.RequiredArgsConstructor;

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
        Client client = clientMapper.toEntity(clientId.value(), request.username().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password()), clock.instant());
        try {
            return ClientContext.runAs(clientId, () -> transactionTemplate.execute(status -> {
                clientRepository.saveAndFlush(client);
                clientCrypto.createClientKey(clientId);
                return clientMapper.toResponseDto(client);
            }));
        } catch (DataIntegrityViolationException e) {
            throw new UsernameTakenException();
        }
    }
}
