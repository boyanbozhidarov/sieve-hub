package com.sievehub.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sievehub.api.mapper.ClientMapper;
import com.sievehub.api.model.dto.client.ClientResponseDto;
import com.sievehub.api.model.entity.ClientEntity;
import com.sievehub.api.repository.ClientRepository;
import com.sievehub.isolation.ClientContext;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientService {

    private final ClientRepository clientRepository;
    private final ClientMapper clientMapper;

    /** The authenticated client. A valid token always belongs to an existing client. */
    @Transactional(readOnly = true)
    public ClientResponseDto getCurrent() {
        ClientEntity client = clientRepository.findById(ClientContext.current().value()).orElseThrow();
        return clientMapper.toResponseDto(client);
    }
}
