package com.sievehub.classifier.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

@Configuration
public class ClassifierConfiguration {

    @Bean
    public ChatModel chatModel(ClassifierProperties properties) {
        ClassifierProperties.Llm llm = properties.llm();
        // Request/response logging stays off: both contain mail content.
        return OpenAiChatModel.builder()
                .baseUrl(llm.baseUrl())
                .apiKey(llm.apiKey())
                .modelName(llm.model())
                .temperature(0.0)
                .reasoningEffort(llm.reasoningEffort())
                .strictJsonSchema(true)
                .timeout(llm.timeout())
                .maxRetries(llm.maxRetries())
                .logRequests(false)
                .logResponses(false)
                .build();
    }

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
