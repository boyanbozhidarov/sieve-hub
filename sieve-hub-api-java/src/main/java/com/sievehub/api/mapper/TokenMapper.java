package com.sievehub.api.mapper;

import java.time.Instant;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.sievehub.api.model.dto.auth.TokenResponseDto;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface TokenMapper {

    @Mapping(target = "tokenType", constant = "Bearer")
    TokenResponseDto toTokenResponseDto(String accessToken, Instant expiresAt);
}
