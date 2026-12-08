package com.sievehub.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.sievehub.api.support.AbstractApiIntegrationTest;
import com.sievehub.api.support.LogCapture;
import com.sievehub.api.web.RequestIdFilter;
import com.sievehub.isolation.logging.MdcKeys;

class RequestIdTest extends AbstractApiIntegrationTest {

    @Test
    void validIncomingRequestIdIsKeptAndEchoed() throws Exception {
        TestClient alice = newClient();

        mockMvc.perform(get("/api/mailboxes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice.token())
                        .header(RequestIdFilter.HEADER, "trace-123.A_b"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestIdFilter.HEADER, "trace-123.A_b"));
    }

    @Test
    void invalidIncomingRequestIdIsReplaced() throws Exception {
        String returned = mockMvc.perform(get("/api/mailboxes").header(RequestIdFilter.HEADER, "evil\" id {}"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getHeader(RequestIdFilter.HEADER);

        assertThat(UUID.fromString(returned)).isNotNull();
    }

    @Test
    void logLinesOfAnAuthenticatedRequestCarryRequestAndClientId() throws Exception {
        TestClient alice = newClient();

        try (LogCapture logs = LogCapture.start()) {
            String requestId = postJson("/api/mailboxes", alice.token(), java.util.Map.of(
                    "displayName", "Work", "host", "imap.example.com", "port", 993,
                    "username", "x@example.com", "appPassword", "pw"))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getHeader(RequestIdFilter.HEADER);

            assertThat(logs.events(event -> event.getFormattedMessage().equals("Mailbox connected")))
                    .singleElement()
                    .satisfies(event -> assertThat(event.getMDCPropertyMap())
                            .containsEntry(MdcKeys.REQUEST_ID, requestId)
                            .containsEntry(MdcKeys.CLIENT_ID, alice.id().toString()));
        }
    }
}
