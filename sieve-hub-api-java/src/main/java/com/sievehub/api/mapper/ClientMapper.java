package com.sievehub.api.mapper;

import java.time.Instant;
import java.util.UUID;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;

import com.sievehub.api.model.dto.client.ClientResponseDto;
import com.sievehub.api.model.entity.ClientEntity;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ClientMapper {

    ClientResponseDto toResponseDto(ClientEntity client);

    /** The username must already be normalized and the password hashed by the caller. */
    ClientEntity toEntity(UUID id, String username, String passwordHash, Instant createdAt);
}
