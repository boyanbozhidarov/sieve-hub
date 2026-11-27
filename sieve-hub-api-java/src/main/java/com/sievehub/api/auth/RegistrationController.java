package com.sievehub.api.auth;

import jakarta.validation.Valid;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sievehub.api.client.ClientResponseDto;

import lombok.RequiredArgsConstructor;

/** Exists only while the administrator enables registration ({@code sieve.api.registration-enabled}). */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("sieve.api.registration-enabled")
public class RegistrationController {

    private final RegistrationService registrationService;

    @PostMapping("/register")
    public ResponseEntity<ClientResponseDto> register(@Valid @RequestBody RegisterRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(registrationService.register(request));
    }
}
