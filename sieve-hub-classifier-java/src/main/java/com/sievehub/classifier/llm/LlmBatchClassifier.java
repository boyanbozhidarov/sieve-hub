package com.sievehub.classifier.llm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.domain.CategoryEnum;
import com.sievehub.classifier.domain.ClassificationProfile;
import com.sievehub.classifier.domain.PriorityEnum;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * Classifies one batch with the model in two phases, because the local provider rejects tools
 * and a structured response format in the same request:
 * <ol>
 *   <li>a tool phase, where the model reads the bodies it needs through {@code read_body};</li>
 *   <li>a verdict phase, without tools, where the answer is forced into a strict JSON schema.</li>
 * </ol>
 * An answer that breaks the verdict contract gets exactly one corrective retry.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmBatchClassifier {

    static final ResponseFormat VERDICT_FORMAT = ResponseFormat.builder()
            .type(ResponseFormatType.JSON)
            .jsonSchema(JsonSchema.builder()
                    .name("batch_verdict")
                    .rootElement(JsonObjectSchema.builder()
                            .addProperty("items", JsonArraySchema.builder()
                                    .items(JsonObjectSchema.builder()
                                            .addStringProperty("id")
                                            .addEnumProperty("category", names(CategoryEnum.values()))
                                            .addEnumProperty("priority", names(PriorityEnum.values()))
                                            .addStringProperty("reason")
                                            .required("id", "category", "priority", "reason")
                                            .additionalProperties(false)
                                            .build())
                                    .build())
                            .required("items")
                            .additionalProperties(false)
                            .build())
                    .build())
            .build();

    private final ChatModel chatModel;
    private final PromptRenderer renderer;
    private final BatchVerdictValidator validator;
    private final JsonMapper jsonMapper;
    private final ClassifierProperties properties;

    /**
     * @throws ModelCallException          when the provider fails
     * @throws InvalidModelOutputException when the answer is still invalid after the corrective retry
     */
    public BatchVerdict classify(ClassificationProfile profile, ClassificationBatch batch) {
        long started = System.nanoTime();
        Conversation conversation = new Conversation();
        conversation.messages.add(renderer.systemMessage(profile));
        conversation.messages.add(renderer.batchMessage(batch));

        int toolCalls = readBodies(conversation, batch);

        conversation.messages.add(renderer.finalAnswerRequest(batch));
        String answer = askForVerdict(conversation);
        VerdictCheck check = validator.check(batch, answer);
        boolean corrected = check.needsCorrection();
        if (corrected) {
            conversation.messages.add(AiMessage.from(answer));
            conversation.messages.add(renderer.correctionRequest(batch, check));
            check = validator.check(batch, askForVerdict(conversation));
            if (check.hasErrors()) {
                throw new InvalidModelOutputException(check.errors());
            }
        }

        log.info("Classified batch: size={}, verdicts={}, missing={}, toolCalls={}, corrected={}, "
                        + "inputTokens={}, outputTokens={}, durationMs={}",
                batch.size(), check.verdicts().size(), check.missingIds().size(), toolCalls, corrected,
                conversation.tokenUsage.inputTokenCount(), conversation.tokenUsage.outputTokenCount(),
                (System.nanoTime() - started) / 1_000_000);
        return new BatchVerdict(check.verdicts(), check.missingIds());
    }

    /** Tool phase. The model's closing text ("READY") is not kept in the conversation. */
    private int readBodies(Conversation conversation, ClassificationBatch batch) {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, jsonMapper, properties.maxToolCalls());
        while (!reader.isExhausted()) {
            AiMessage reply = conversation.send(ChatRequest.builder()
                    .toolSpecifications(BatchBodyReader.SPECIFICATION));
            if (!reply.hasToolExecutionRequests()) {
                break;
            }
            conversation.messages.add(reply);
            reply.toolExecutionRequests().forEach(request -> conversation.messages.add(reader.execute(request)));
        }
        return reader.calls();
    }

    private String askForVerdict(Conversation conversation) {
        String text = conversation.send(ChatRequest.builder().responseFormat(VERDICT_FORMAT)).text();
        return text == null ? "" : text;
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private final class Conversation {

        private final List<ChatMessage> messages = new ArrayList<>();
        private TokenUsage tokenUsage = new TokenUsage(0, 0);

        AiMessage send(ChatRequest.Builder request) {
            ChatResponse response;
            try {
                response = chatModel.chat(request.messages(messages).build());
            } catch (RuntimeException e) {
                throw new ModelCallException(e);
            }
            if (response.tokenUsage() != null) {
                tokenUsage = tokenUsage.add(response.tokenUsage());
            }
            return response.aiMessage();
        }
    }
}
