package com.sievehub.classifier.model.dto;

import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;

/** A validated verdict for one batch item. */
public record ItemVerdict(CategoryEnum category, PriorityEnum priority, String reason) {
}
