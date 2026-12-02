package com.sievehub.api.controller;

import jakarta.validation.Valid;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sievehub.api.model.dto.auth.RegisterRequestDto;
import com.sievehub.api.model.dto.client.ClientResponseDto;
import com.sievehub.api.service.RegistrationService;

import lombok.RequiredArgsConstructor;

/** Exists only while the administrator enables registration ({@code sieve.api.registration-enabled}). */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("sieve.api.registration-enabled")
public class RegistrationController {

    private final RegistrationService registrationService;

    /** Creates a new client account and its own encryption key. Log in afterwards to get a token. */
    @PostMapping("/register")
    public ResponseEntity<ClientResponseDto> register(@Valid @RequestBody RegisterRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(registrationService.register(request));
    }
}
