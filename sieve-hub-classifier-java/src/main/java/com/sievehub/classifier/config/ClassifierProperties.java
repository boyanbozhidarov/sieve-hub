package com.sievehub.classifier.config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import dev.langchain4j.model.output.TokenUsage;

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
     * @param price           of {@code model}, for the cost that is logged per call and per batch
     */
    public record Llm(
            @NotBlank String baseUrl,
            @NotBlank String apiKey,
            @NotBlank String model,
            @NotNull Duration timeout,
            @Min(0) int maxRetries,
            @Nullable Boolean enableThinking,
            @Valid @NotNull Price price) {
    }

    /**
     * Provider prices in US dollars per million tokens.
     */
    public record Price(@NotNull @PositiveOrZero BigDecimal inputPerMillion,
                        @NotNull @PositiveOrZero BigDecimal outputPerMillion) {

        private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

        /** Token counts a provider does not report count as zero. */
        public BigDecimal costUsd(TokenUsage usage) {
            BigDecimal input = inputPerMillion.multiply(BigDecimal.valueOf(orZero(usage.inputTokenCount())));
            BigDecimal output = outputPerMillion.multiply(BigDecimal.valueOf(orZero(usage.outputTokenCount())));
            return input.add(output).divide(MILLION, 8, RoundingMode.HALF_UP).stripTrailingZeros();
        }

        private static int orZero(@Nullable Integer count) {
            return count == null ? 0 : count;
        }
    }
}
