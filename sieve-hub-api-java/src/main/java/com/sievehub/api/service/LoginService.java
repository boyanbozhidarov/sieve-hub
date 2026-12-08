package com.sievehub.api.service;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.sievehub.api.model.dto.auth.LoginRequestDto;
import com.sievehub.api.model.dto.auth.TokenResponseDto;
import com.sievehub.api.repository.LoginLookupRepository;
import com.sievehub.isolation.model.ClientId;

import lombok.extern.slf4j.Slf4j;

/** Logs the outcome by client id only; the username and the password are never logged. */
@Slf4j
@Service
public class LoginService {

    private final LoginLookupRepository loginLookupRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    /** Compared against when the username does not exist, so both cases take the same time. */
    private final String dummyHash;

    public LoginService(LoginLookupRepository loginLookupRepository, PasswordEncoder passwordEncoder,
                        TokenService tokenService) {
        this.loginLookupRepository = loginLookupRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** @throws BadCredentialsException for an unknown username or a wrong password alike */
    public TokenResponseDto login(LoginRequestDto request) {
        Optional<LoginLookupRepository.LoginRecord> login =
                loginLookupRepository.findByUsername(request.username().toLowerCase(Locale.ROOT));
        String hash = login.map(LoginLookupRepository.LoginRecord::passwordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (login.isEmpty()) {
            log.warn("Login failed: unknown user");
            throw new BadCredentialsException("Invalid username or password");
        }
        UUID clientId = login.get().clientId();
        if (!matches) {
            log.atWarn().addKeyValue("clientId", clientId).log("Login failed: wrong password");
            throw new BadCredentialsException("Invalid username or password");
        }
        log.atInfo().addKeyValue("clientId", clientId).log("Login succeeded");
        return tokenService.issue(new ClientId(clientId));
    }
}
