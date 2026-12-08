package com.sievehub.classifier.config;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sievehub.classifier.llm.LlmCallLogger;

import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

@Configuration
public class ClassifierConfiguration {

    @Bean
    public ChatModel chatModel(ClassifierProperties properties) {
        ClassifierProperties.Llm llm = properties.llm();
        // Request/response logging stays off: both contain mail content.
        OpenAiChatModel.OpenAiChatModelBuilder builder = OpenAiChatModel.builder()
                .baseUrl(llm.baseUrl())
                .apiKey(llm.apiKey())
                .modelName(llm.model())
                .temperature(0.0)
                // Lets AI Services force typed answers into a strict JSON schema (response_format).
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .strictJsonSchema(true)
                .timeout(llm.timeout())
                .maxRetries(llm.maxRetries())
                .logRequests(false)
                .logResponses(false)
                // Ids, tokens, cost and latency only.
                .listeners(List.of(new LlmCallLogger(llm.price())));
        if (llm.enableThinking() != null) {
            builder.customParameters(Map.of("enable_thinking", llm.enableThinking()));
        }
        return builder.build();
    }

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
