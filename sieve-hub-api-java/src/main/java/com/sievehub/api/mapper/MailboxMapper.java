package com.sievehub.api.makpper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.sievehub.api.mailbox.CreateMailboxRequestDto;
import com.sievehub.api.mailbox.Mailbox;
import com.sievehub.api.mailbox.MailboxResponseDto;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface MailboxMapper {

    MailboxResponseDto toResponseDto(Mailbox mailbox);

    List<MailboxResponseDto> toResponseDtos(List<Mailbox> mailboxes);

    /** The app password is not part of the mailbox; it is stored encrypted as a separate credential. */
    @Mapping(target = "provider", constant = "IMAP")
    Mailbox toEntity(CreateMailboxRequestDto request, UUID id, UUID clientId, Instant createdAt);
}
