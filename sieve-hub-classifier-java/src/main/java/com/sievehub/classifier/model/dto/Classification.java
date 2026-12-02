package com.sievehub.classifier.model.dto;

import java.util.Objects;

import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.DecidedByEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;

/**
 * Final verdict for one message.
 *
 * <p>Invariant: {@code category == NOT_IMPORTANT} exactly when {@code priority == NONE}.
 */
public record Classification(
        String messageId,
        PriorityEnum priority,
        CategoryEnum category,
        String reason,
        DecidedByEnum decidedBy,
        String model) {

    public Classification {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(decidedBy, "decidedBy");
        Objects.requireNonNull(model, "model");
        if (!isConsistent(priority, category)) {
            throw new IllegalArgumentException(
                    "priority " + priority + " does not match category " + category);
        }
    }

    public static boolean isConsistent(PriorityEnum priority, CategoryEnum category) {
        return category.isImportant() == (priority != PriorityEnum.NONE);
    }

    public boolean isImportant() {
        return category.isImportant();
    }
}
