package com.sievehub.classifier.model.dto;

import java.util.Objects;

import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;

/** An earlier verdict of the conversation a message belongs to. */
public record ThreadVerdict(PriorityEnum priority, CategoryEnum category, String reason) {

    public ThreadVerdict {
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(reason, "reason");
    }
}
