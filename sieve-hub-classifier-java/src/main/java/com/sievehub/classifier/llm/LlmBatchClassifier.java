package com.sievehub.classifier.llm;

import org.springframework.stereotype.Component;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.exception.InvalidModelOutputException;
import com.sievehub.classifier.exception.ModelCallException;
import com.sievehub.classifier.model.dto.BatchVerdict;
import com.sievehub.classifier.model.dto.BatchVerdictAnswer;
import com.sievehub.classifier.model.dto.ClassificationProfile;
import com.sievehub.classifier.model.dto.VerdictCheck;

import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.guardrail.OutputGuardrailException;
import dev.langchain4j.guardrail.config.OutputGuardrailsConfig;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.output.TokenUsage;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Classifies one batch with two LangChain4j AI Services that share one chat memory, so tools and the
 * structured response format are never sent in the same request (some OpenAI-compatible servers reject
 * that combination; DashScope accepts it):
 * <ol>
 *   <li>{@link BodyReadingAssistant}: the model reads the bodies it needs through the {@code read_body}
 *       tool ({@link BatchBodyReader});</li>
 *   <li>{@link VerdictAssistant}: without tools, the answer is forced into the strict JSON schema of
 *       {@link BatchVerdictAnswer} and checked by {@link BatchVerdictGuardrail}, which allows one
 *       corrective reprompt.</li>
 * </ol>
 * Mail content is passed as {@link TextContent}, never as a {@code @UserMessage} template, so
 * {@code {{...}}} in an e-mail is not treated as a template variable.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmBatchClassifier {

    /** Room for the system message, the batch, every tool round trip, the verdict and one correction. */
    private static final int FIXED_MEMORY_MESSAGES = 10;

    private final ChatModel chatModel;
    private final PromptRenderer renderer;
    private final BatchVerdictValidator validator;
    private final ClassifierProperties properties;

    /**
     * @throws ModelCallException          when the provider fails
     * @throws InvalidModelOutputException when the answer is still invalid after the corrective retry
     */
    public BatchVerdict classify(ClassificationProfile profile, ClassificationBatch batch) {
        long started = System.nanoTime();
        String systemMessage = renderer.systemMessage(profile).text();
        ChatMemory memory = MessageWindowChatMemory.withMaxMessages(
                FIXED_MEMORY_MESSAGES + 3 * properties.maxToolCalls());
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, properties.maxToolCalls());
        BatchVerdictGuardrail guardrail = new BatchVerdictGuardrail(batch, validator, renderer);

        TokenUsage tokenUsage = new TokenUsage(0, 0);
        Result<BatchVerdictAnswer> verdict;
        try {
            TextContent batchMessage = TextContent.from(renderer.batchMessage(batch).singleText());
            if (properties.maxToolCalls() > 0) {
                tokenUsage = tokenUsage.add(bodyReadingAssistant(systemMessage, memory, reader)
                        .readBodies(batchMessage).tokenUsage());
            } else {
                memory.add(renderer.batchMessage(batch));
            }
            verdict = verdictAssistant(systemMessage, memory, guardrail)
                    .decide(TextContent.from(renderer.finalAnswerRequest(batch).singleText()));
        } catch (OutputGuardrailException e) {
            throw new InvalidModelOutputException(guardrail.lastCheck().errorCounts());
        } catch (RuntimeException e) {
            throw new ModelCallException(e);
        }
        tokenUsage = tokenUsage.add(verdict.tokenUsage());

        VerdictCheck check = guardrail.acceptedCheck();
        log.atInfo()
                .addKeyValue("model", properties.llm().model())
                .addKeyValue("size", batch.size())
                .addKeyValue("verdicts", check.verdicts().size())
                .addKeyValue("missing", check.missingIds().size())
                .addKeyValue("toolCalls", reader.calls())
                .addKeyValue("corrected", guardrail.corrected())
                .addKeyValue("inputTokens", tokenUsage.inputTokenCount())
                .addKeyValue("outputTokens", tokenUsage.outputTokenCount())
                .addKeyValue("costUsd", properties.llm().price().costUsd(tokenUsage))
                .addKeyValue("durationMs", (System.nanoTime() - started) / 1_000_000)
                .log("Classified batch");
        return new BatchVerdict(check.verdicts(), check.missingIds());
    }

    private BodyReadingAssistant bodyReadingAssistant(String systemMessage, ChatMemory memory, BatchBodyReader reader) {
        return AiServices.builder(BodyReadingAssistant.class)
                .chatModel(chatModel)
                .chatMemory(memory)
                .systemMessageProvider(memoryId -> systemMessage)
                .tools(reader)
                .hallucinatedToolNameStrategy(reader::unknownTool)
                .toolArgumentsErrorHandler(reader::invalidArguments)
                // An unexpected tool failure fails the batch (pending) instead of sending internals to the model.
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm())
                // Round trips, not calls: one more than the limit lets the model read LIMIT_REACHED and stop.
                .maxSequentialToolsInvocations(properties.maxToolCalls() + 2)
                .build();
    }

    private VerdictAssistant verdictAssistant(String systemMessage, ChatMemory memory, BatchVerdictGuardrail guardrail) {
        return AiServices.builder(VerdictAssistant.class)
                .chatModel(chatModel)
                .chatMemory(memory)
                .systemMessageProvider(memoryId -> systemMessage)
                .outputGuardrails(guardrail)
                .outputGuardrailsConfig(OutputGuardrailsConfig.builder()
                        .maxRetries(BatchVerdictGuardrail.MAX_ATTEMPTS)
                        .build())
                .build();
    }

    /** Tool phase. Its closing text ("READY") is not used. */
    interface BodyReadingAssistant {

        Result<String> readBodies(TextContent batchMessage);
    }

    /** Verdict phase, without tools. */
    interface VerdictAssistant {

        Result<BatchVerdictAnswer> decide(TextContent finalAnswerRequest);
    }
}
