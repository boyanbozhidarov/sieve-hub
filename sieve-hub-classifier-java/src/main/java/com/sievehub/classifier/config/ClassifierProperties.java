package com.sievehub.classifier.config;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param batchSize      messages per model request; models miss rows in long lists
 * @param snippetChars   body characters sent up front with every message
 * @param bodyMaxChars   cap for one body returned by the read_body tool
 * @param maxToolCalls   read_body calls allowed per batch
 * @param maxReasonChars longest accepted reason
 */
@Validated
@ConfigurationProperties("sieve.classifier")
public record ClassifierProperties(
        @Valid @NotNull Llm llm,
        @Min(1) @Max(100) int batchSize,
        @Min(0) int snippetChars,
        @Min(100) int bodyMaxChars,
        @Min(0) int maxToolCalls,
        @Min(20) int maxReasonChars) {

    /**
     * OpenAI-compatible model endpoint of Alibaba Cloud Model Studio (DashScope).
     *
     * @param enableThinking  sent as {@code enable_thinking} when set; Qwen models on DashScope think
     *                        unless it is {@code false}
     */
    public record Llm(
            @NotBlank String baseUrl,
            @NotBlank String apiKey,
            @NotBlank String model,
            @NotNull Duration timeout,
            @Min(0) int maxRetries,
            @Nullable Boolean enableThinking) {
    }
}
