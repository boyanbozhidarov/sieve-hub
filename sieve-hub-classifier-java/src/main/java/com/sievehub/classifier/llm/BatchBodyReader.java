package com.sievehub.classifier.llm;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.service.tool.ToolErrorContext;
import dev.langchain4j.service.tool.ToolErrorHandlerResult;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

/**
 * The read-only {@code read_body} tool for one batch. It can only return messages of that batch
 * and stops serving bodies after {@code maxCalls} calls; every call, even an invalid one, counts.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class BatchBodyReader {

    static final String TOOL_NAME = "read_body";

    static final String UNKNOWN_ID = "error: unknown id - only ids from the current list can be read";
    static final String LIMIT_REACHED = "error: tool limit reached - decide from what you have";
    static final String UNKNOWN_TOOL = "error: unknown tool - only read_body is available";

    private final ClassificationBatch batch;
    private final PromptRenderer renderer;
    private final int maxCalls;
    private int calls;

    @Tool(name = TOOL_NAME, value = "Returns the full text (headers and body) of one message from the current list. "
            + "Use it only when sender, subject and snippet are not enough to decide.")
    public String readBody(@P("Id of the message in the current list, e.g. m1") String id) {
        if (isExhausted()) {
            return LIMIT_REACHED;
        }
        calls++;
        return batch.find(id).map(renderer::toolResult).orElse(UNKNOWN_ID);
    }

    /** For {@code hallucinatedToolNameStrategy}: a tool the model invented. Does not count. */
    ToolExecutionResultMessage unknownTool(ToolExecutionRequest request) {
        return ToolExecutionResultMessage.from(request, UNKNOWN_TOOL);
    }

    /** For {@code toolArgumentsErrorHandler}: arguments that are not {@code {"id": "..."}}. */
    ToolErrorHandlerResult invalidArguments(Throwable error, ToolErrorContext context) {
        if (isExhausted()) {
            return ToolErrorHandlerResult.text(LIMIT_REACHED);
        }
        calls++;
        return ToolErrorHandlerResult.text(UNKNOWN_ID);
    }

    boolean isExhausted() {
        return calls >= maxCalls;
    }

    int calls() {
        return calls;
    }
}
