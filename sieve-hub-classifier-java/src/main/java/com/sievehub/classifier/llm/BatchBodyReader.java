package com.sievehub.classifier.llm;

import java.util.Optional;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The read-only {@code read_body} tool for one batch. It can only return messages of that batch
 * and stops serving bodies after {@code maxCalls} calls.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class BatchBodyReader {

    static final String TOOL_NAME = "read_body";

    static final ToolSpecification SPECIFICATION = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("Returns the full text (headers and body) of one message from the current list. "
                    + "Use it only when sender, subject and snippet are not enough to decide.")
            .parameters(JsonObjectSchema.builder()
                    .addStringProperty("id", "Id of the message in the current list, e.g. m1")
                    .required("id")
                    .build())
            .build();

    static final String UNKNOWN_ID = "error: unknown id - only ids from the current list can be read";
    static final String LIMIT_REACHED = "error: tool limit reached - decide from what you have";
    static final String UNKNOWN_TOOL = "error: unknown tool - only read_body is available";

    private final ClassificationBatch batch;
    private final PromptRenderer renderer;
    private final JsonMapper jsonMapper;
    private final int maxCalls;
    private int calls;

    ToolExecutionResultMessage execute(ToolExecutionRequest request) {
        return ToolExecutionResultMessage.from(request, result(request));
    }

    boolean isExhausted() {
        return calls >= maxCalls;
    }

    int calls() {
        return calls;
    }

    private String result(ToolExecutionRequest request) {
        if (!TOOL_NAME.equals(request.name())) {
            return UNKNOWN_TOOL;
        }
        if (isExhausted()) {
            return LIMIT_REACHED;
        }
        calls++;
        return requestedId(request.arguments())
                .flatMap(batch::find)
                .map(renderer::toolResult)
                .orElse(UNKNOWN_ID);
    }

    private Optional<String> requestedId(String arguments) {
        try {
            JsonNode id = jsonMapper.readTree(arguments).get("id");
            return id != null && id.isString() ? Optional.of(id.stringValue()) : Optional.empty();
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }
}
