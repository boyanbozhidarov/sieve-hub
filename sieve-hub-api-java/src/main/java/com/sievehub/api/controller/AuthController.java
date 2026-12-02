package com.sievehub.api.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sievehub.api.model.dto.auth.LoginRequestDto;
import com.sievehub.api.model.dto.auth.TokenResponseDto;
import com.sievehub.api.service.LoginService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final LoginService loginService;

    /**
     * Exchanges username and password for a Bearer JWT whose subject is the client id. An unknown
     * user and a wrong password give the same 401.
     */
    @PostMapping("/login")
    public ResponseEntity<TokenResponseDto> login(@Valid @RequestBody LoginRequestDto request) {
        return ResponseEntity.ok(loginService.login(request));
    }
}
