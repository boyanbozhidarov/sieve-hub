package com.sievehub.api.mailbox;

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

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/mailboxes")
@RequiredArgsConstructor
public class MailboxController {

    private final MailboxService mailboxService;

    @PostMapping
    public ResponseEntity<MailboxResponseDto> create(@Valid @RequestBody CreateMailboxRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mailboxService.create(request));
    }

    @GetMapping
    public ResponseEntity<List<MailboxResponseDto>> list() {
        return ResponseEntity.ok(mailboxService.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MailboxResponseDto> get(@PathVariable UUID id) {
        return ResponseEntity.ok(mailboxService.get(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        mailboxService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
