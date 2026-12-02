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
        if (login.isEmpty() || !matches) {
            throw new BadCredentialsException("Invalid username or password");
        }
        return tokenService.issue(new ClientId(login.get().clientId()));
    }
}
