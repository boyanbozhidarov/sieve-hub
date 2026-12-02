package com.sievehub.classifier.model.dto;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * What is known about the conversation of a message before it is classified.
 *
 * @param ownMessage       the message was sent by the mailbox owner
 * @param importantVerdict the newest important verdict of the same conversation, if there is one
 */
public record ThreadContext(boolean ownMessage, @Nullable ThreadVerdict importantVerdict) {

    public static final ThreadContext NONE = new ThreadContext(false, null);

    public Optional<ThreadVerdict> findImportantVerdict() {
        return Optional.ofNullable(importantVerdict);
    }
}
