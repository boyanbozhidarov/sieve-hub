package com.sievehub.classifier.llm;

import com.sievehub.classifier.domain.CategoryEnum;
import com.sievehub.classifier.domain.PriorityEnum;

/** A validated verdict for one batch item. */
public record ItemVerdict(CategoryEnum category, PriorityEnum priority, String reason) {
}
