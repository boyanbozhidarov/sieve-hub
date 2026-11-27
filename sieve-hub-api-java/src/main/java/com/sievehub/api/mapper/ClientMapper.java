package com.sievehub.api.mapper;

import java.time.Instant;
import java.util.UUID;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;

import com.sievehub.api.client.Client;
import com.sievehub.api.client.ClientResponseDto;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ClientMapper {

    ClientResponseDto toResponseDto(Client client);

    /** The username must already be normalized and the password hashed by the caller. */
    Client toEntity(UUID id, String username, String passwordHash, Instant createdAt);
}
