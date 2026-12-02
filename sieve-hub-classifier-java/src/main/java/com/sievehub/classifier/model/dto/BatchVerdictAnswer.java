package com.sievehub.classifier.model.dto;

import java.util.List;

import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;

/**
 * The shape of the model's final answer for one batch. AI Services turn it into the strict JSON schema
 * of the verdict request; the answer itself is validated by {@code BatchVerdictValidator}.
 */
public record BatchVerdictAnswer(List<Item> items) {

    /** @param id the opaque batch item id ({@code m1}, {@code m2}, …) */
    public record Item(String id, CategoryEnum category, PriorityEnum priority, String reason) {
    }
}
