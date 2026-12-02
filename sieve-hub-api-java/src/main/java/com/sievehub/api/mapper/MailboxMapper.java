package com.sievehub.api.mapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.sievehub.api.model.dto.mailbox.ConnectMailboxRequestDto;
import com.sievehub.api.model.dto.mailbox.MailboxResponseDto;
import com.sievehub.api.model.entity.MailboxEntity;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface MailboxMapper {

    MailboxResponseDto toResponseDto(MailboxEntity mailbox);

    List<MailboxResponseDto> toResponseDtos(List<MailboxEntity> mailboxes);

    /** The app password is not part of the mailbox; it is stored encrypted as a separate credential. */
    @Mapping(target = "provider", constant = "IMAP")
    MailboxEntity toEntity(ConnectMailboxRequestDto request, UUID id, UUID clientId, Instant createdAt);
}
