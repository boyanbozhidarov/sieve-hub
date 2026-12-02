package com.sievehub.api.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sievehub.api.model.dto.mailbox.ConnectMailboxRequestDto;
import com.sievehub.api.model.dto.mailbox.MailboxResponseDto;
import com.sievehub.api.service.MailboxService;

import lombok.RequiredArgsConstructor;

/**
 * Mailboxes the authenticated client has connected to Sieve Hub. Connecting registers an existing
 * mailbox at a provider for reading; it never creates or changes anything at the provider.
 * Another client's mailbox gives the same 404 as a missing one.
 */
@RestController
@RequestMapping("/api/mailboxes")
@RequiredArgsConstructor
public class MailboxController {

    private final MailboxService mailboxService;

    /**
     * Connects an existing IMAP mailbox (host, user, app password) so that Sieve Hub starts reading it.
     * The app password is stored encrypted and never returned. The credentials are not checked here.
     */
    @PostMapping
    public ResponseEntity<MailboxResponseDto> connect(@Valid @RequestBody ConnectMailboxRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mailboxService.connect(request));
    }

    /** All mailboxes the client has connected, oldest first. */
    @GetMapping
    public ResponseEntity<List<MailboxResponseDto>> listConnected() {
        return ResponseEntity.ok(mailboxService.listConnected());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MailboxResponseDto> getConnected(@PathVariable UUID id) {
        return ResponseEntity.ok(mailboxService.getConnected(id));
    }

    /**
     * Disconnects the mailbox: Sieve Hub stops reading it and deletes its settings and app password.
     * Nothing is deleted at the provider.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> disconnect(@PathVariable UUID id) {
        mailboxService.disconnect(id);
        return ResponseEntity.noContent().build();
    }
}
