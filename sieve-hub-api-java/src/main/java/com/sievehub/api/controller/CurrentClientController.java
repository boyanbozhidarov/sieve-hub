package com.sievehub.api.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sievehub.api.model.dto.client.ClientResponseDto;
import com.sievehub.api.service.ClientService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/clients/current")
@RequiredArgsConstructor
public class CurrentClientController {

    private final ClientService clientService;

    /** The account of the authenticated client (the owner of the Bearer token). */
    @GetMapping
    public ResponseEntity<ClientResponseDto> getCurrentClient() {
        return ResponseEntity.ok(clientService.getCurrent());
    }
}
