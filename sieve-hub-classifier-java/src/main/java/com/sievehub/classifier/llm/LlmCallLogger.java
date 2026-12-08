package com.sievehub.classifier.llm;

import com.sievehub.classifier.config.ClassifierProperties;

import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.output.TokenUsage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Logs model, tokens, cost and latency of every model call (plan 2.6) at DEBUG; the batch summary
 * in {@link LlmBatchClassifier} is the INFO line. Never logs the request or the response: both
 * contain mail content.
 */
@Slf4j
@RequiredArgsConstructor
public class LlmCallLogger implements ChatModelListener {

    private static final String STARTED_AT = LlmCallLogger.class.getName() + ".startedAt";

    private final ClassifierProperties.Price price;

    @Override
    public void onRequest(ChatModelRequestContext context) {
        context.attributes().put(STARTED_AT, System.nanoTime());
    }

    @Override
    public void onResponse(ChatModelResponseContext context) {
        ChatResponseMetadata metadata = context.chatResponse().metadata();
        TokenUsage usage = metadata.tokenUsage() == null ? new TokenUsage(0, 0) : metadata.tokenUsage();
        log.atDebug()
                .addKeyValue("model", metadata.modelName())
                .addKeyValue("inputTokens", usage.inputTokenCount())
                .addKeyValue("outputTokens", usage.outputTokenCount())
                .addKeyValue("costUsd", price.costUsd(usage))
                .addKeyValue("durationMs", durationMs(context.attributes().get(STARTED_AT)))
                .addKeyValue("finishReason", metadata.finishReason())
                .log("Model call");
    }

    @Override
    public void onError(ChatModelErrorContext context) {
        // The batch failure is logged at WARN by EmailClassificationService.
        log.atDebug()
                .addKeyValue("errorType", context.error().getClass().getSimpleName())
                .addKeyValue("durationMs", durationMs(context.attributes().get(STARTED_AT)))
                .log("Model call failed");
    }

    private static long durationMs(Object startedAt) {
        return (System.nanoTime() - (long) startedAt) / 1_000_000;
    }
}
