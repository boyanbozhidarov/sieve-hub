package com.sievehub.api.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;
import org.testcontainers.vault.VaultContainer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the API against real PostgreSQL (roles created by the same init script as in Docker), Vault
 * and RabbitMQ. The application connects as {@code sieve_api_app}, so row-level security is active.
 */
@SpringBootTest(properties = "sieve.api.registration-enabled=true")
@AutoConfigureMockMvc
public abstract class AbstractApiIntegrationTest {

    protected static final String JWT_SECRET =
            Base64.getEncoder().encodeToString("test-secret-of-at-least-32-bytes!!".getBytes());
    protected static final String PASSWORD = "correct horse battery";

    protected static final String MAILBOX_READER_PASSWORD = "mailbox-reader-pw";

    private static final String VAULT_TOKEN = "test-root-token";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine")
            .withEnv("SIEVE_API_MIGRATOR_PASSWORD", "migrator-pw")
            .withEnv("SIEVE_API_APP_PASSWORD", "app-pw")
            .withEnv("SIEVE_MAILBOX_READER_APP_PASSWORD", MAILBOX_READER_PASSWORD)
            .withCopyFileToContainer(
                    MountableFile.forHostPath("src/main/docker/postgres-init/01-api-roles.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-api-roles.sh");

    private static final VaultContainer<?> VAULT = new VaultContainer<>("hashicorp/vault:2.2.2")
            .withVaultToken(VAULT_TOKEN)
            .withInitCommand("secrets enable transit");

    private static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4-alpine");

    static {
        POSTGRES.start();
        VAULT.start();
        RABBITMQ.start();
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected JsonMapper jsonMapper;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.password", () -> "app-pw");
        registry.add("spring.flyway.password", () -> "migrator-pw");
        registry.add("sieve.api.jwt.secret", () -> JWT_SECRET);
        registry.add("sieve.isolation.vault.uri", VAULT::getHttpHostAddress);
        registry.add("sieve.isolation.vault.token", () -> VAULT_TOKEN);
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
    }

    /** Registers a client with a unique username and returns its access token. */
    protected TestClient newClient() throws Exception {
        String username = "user-" + UUID.randomUUID().toString().substring(0, 8);
        JsonNode registered = json(postJson("/api/auth/register", null,
                Map.of("username", username, "password", PASSWORD)).andExpect(status().isCreated()));
        JsonNode token = json(postJson("/api/auth/login", null, Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()));
        return new TestClient(UUID.fromString(registered.get("id").stringValue()), username,
                token.get("accessToken").stringValue());
    }

    protected UUID connectMailbox(TestClient client, String appPassword) throws Exception {
        JsonNode mailbox = json(postJson("/api/mailboxes", client.token(), Map.of(
                "displayName", "Work", "host", "imap.example.com", "port", 993,
                "username", client.username() + "@example.com", "appPassword", appPassword))
                .andExpect(status().isCreated()));
        return UUID.fromString(mailbox.get("id").stringValue());
    }

    protected ResultActions postJson(String path, String token, Object body) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(jsonMapper.writeValueAsString(body));
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions getAs(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    protected JsonNode json(ResultActions result) throws Exception {
        return jsonMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    protected record TestClient(UUID id, String username, String token) {
    }
}
