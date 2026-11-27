package com.sievehub.api;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.sievehub.api.support.AbstractApiIntegrationTest;

@TestPropertySource(properties = "sieve.api.registration-enabled=false")
class RegistrationDisabledTest extends AbstractApiIntegrationTest {

    @Test
    void registerEndpointDoesNotExist() throws Exception {
        postJson("/api/auth/register", null, Map.of("username", "someone", "password", PASSWORD))
                .andExpect(status().isNotFound());
    }
}
