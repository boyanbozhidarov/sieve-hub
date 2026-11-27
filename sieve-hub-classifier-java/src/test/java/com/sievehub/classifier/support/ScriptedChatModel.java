package com.sievehub.classifier.support;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;

/** ChatModel that replays scripted replies in order and records every request. */
public class ScriptedChatModel implements ChatModel {

    private final Deque<Supplier<AiMessage>> replies = new ArrayDeque<>();
    private final List<ChatRequest> requests = new ArrayList<>();

    public ScriptedChatModel text(String text) {
        replies.add(() -> AiMessage.from(text));
        return this;
    }

    public ScriptedChatModel toolCalls(String... ids) {
        List<ToolExecutionRequest> calls = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            calls.add(ToolExecutionRequest.builder()
                    .id("call-" + requests.size() + "-" + i + "-" + replies.size())
                    .name("read_body")
                    .arguments("{\"id\":\"" + ids[i] + "\"}")
                    .build());
        }
        replies.add(() -> AiMessage.from(calls));
        return this;
    }

    public ScriptedChatModel failure(RuntimeException exception) {
        replies.add(() -> {
            throw exception;
        });
        return this;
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
