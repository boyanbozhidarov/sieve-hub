package com.sievehub.classifier.domain;

import java.util.Objects;

/** An earlier verdict of the conversation a message belongs to. */
public record ThreadVerdict(PriorityEnum priority, CategoryEnum category, String reason) {

    public ThreadVerdict {
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(reason, "reason");
    }
}
