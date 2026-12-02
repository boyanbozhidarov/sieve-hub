package com.sievehub.classifier.support;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;

/**
 * ChatModel that replays scripted replies in order and records every request. Like the real model it
 * supports JSON schema response formats, so AI Services send typed answers as {@code response_format}.
 */
public class ScriptedChatModel implements ChatModel {

    private final Deque<Supplier<AiMessage>> replies = new ArrayDeque<>();
    private final List<ChatRequest> requests = new ArrayList<>();

    public ScriptedChatModel text(String text) {
        replies.add(() -> AiMessage.from(text));
        return this;
    }

    public ScriptedChatModel toolCalls(String... ids) {
        List<ToolExecutionRequest> calls = new ArrayList<>();
        for (String id : ids) {
            calls.add(call("read_body", "{\"id\":\"" + id + "\"}"));
        }
        replies.add(() -> AiMessage.from(calls));
        return this;
    }

    /** One tool call with any name and raw arguments, e.g. an invented tool or malformed JSON. */
    public ScriptedChatModel rawToolCall(String name, String arguments) {
        ToolExecutionRequest call = call(name, arguments);
        replies.add(() -> AiMessage.from(List.of(call)));
        return this;
    }

    private ToolExecutionRequest call(String name, String arguments) {
        return ToolExecutionRequest.builder()
                .id("call-" + replies.size() + "-" + System.nanoTime())
                .name(name)
                .arguments(arguments)
                .build();
    }

    public ScriptedChatModel failure(RuntimeException exception) {
        replies.add(() -> {
            throw exception;
        });
        return this;
    }

    @Override
    public Set<Capability> supportedCapabilities() {
        return Set.of(Capability.RESPONSE_FORMAT_JSON_SCHEMA);
    }

    public List<ChatRequest> requests() {
        return requests;
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
        requests.add(request);
        if (replies.isEmpty()) {
            throw new AssertionError("No scripted reply left for request " + requests.size());
        }
        return ChatResponse.builder()
                .aiMessage(replies.poll().get())
                .tokenUsage(new TokenUsage(10, 5))
                .build();
    }
}
