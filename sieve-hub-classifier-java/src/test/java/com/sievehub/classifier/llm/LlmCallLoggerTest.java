package com.sievehub.classifier.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.support.LogCapture;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.output.TokenUsage;

class LlmCallLoggerTest {

    private static final String MAIL_TEXT = "Dear Anna, the secret code is 4711";

    private final LlmCallLogger listener =
            new LlmCallLogger(new ClassifierProperties.Price(new BigDecimal("0.05"), new BigDecimal("0.40")));
    private final ChatRequest request = ChatRequest.builder().messages(UserMessage.from(MAIL_TEXT)).build();
    private final Map<Object, Object> attributes = new HashMap<>();

    @Test
    void response_logsModelTokensCostAndDurationButNoContent() {
        ChatResponse response = ChatResponse.builder()
                .aiMessage(AiMessage.from("Reply quoting " + MAIL_TEXT))
                .metadata(ChatResponseMetadata.builder()
                        .modelName("qwen-test")
                        .tokenUsage(new TokenUsage(1_000_000, 500_000))
                        .build())
                .build();

        try (LogCapture logs = LogCapture.start()) {
            listener.onRequest(new ChatModelRequestContext(request, ModelProvider.OPEN_AI, attributes));
            listener.onResponse(new ChatModelResponseContext(response, request, ModelProvider.OPEN_AI, attributes));

            assertThat(logs.events()).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).isEqualTo("Model call");
                assertThat(LogCapture.hasKeyValue(event, "model", "qwen-test")).isTrue();
                assertThat(LogCapture.hasKeyValue(event, "inputTokens", 1_000_000)).isTrue();
                assertThat(LogCapture.hasKeyValue(event, "costUsd", "0.25")).isTrue();
            });
            assertThat(logs.render()).doesNotContain("secret code");
        }
    }

    @Test
    void error_logsTheErrorTypeOnly() {
        try (LogCapture logs = LogCapture.start()) {
            listener.onRequest(new ChatModelRequestContext(request, ModelProvider.OPEN_AI, attributes));
            listener.onError(new ChatModelErrorContext(new IllegalStateException("echo: " + MAIL_TEXT), request,
                    ModelProvider.OPEN_AI, attributes));

            assertThat(logs.render()).contains("IllegalStateException").doesNotContain("secret code");
        }
    }
}
