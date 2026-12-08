package com.sievehub.classifier.llm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.model.dto.Classification;
import com.sievehub.classifier.model.dto.ItemVerdict;
import com.sievehub.classifier.model.dto.VerdictCheck;
import com.sievehub.classifier.model.dto.VerdictError;
import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;
import com.sievehub.classifier.model.enums.VerdictErrorEnum;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Output guardrail: checks a model answer against the verdict contract of its batch
 * (known and unique ids, valid enums, category/priority consistency, a bounded reason).
 */
@Component
@RequiredArgsConstructor
public class BatchVerdictValidator {

    private static final int MAX_QUOTED_ID_CHARS = 20;

    private final JsonMapper jsonMapper;
    private final ClassifierProperties properties;

    public VerdictCheck check(ClassificationBatch batch, String answer) {
        JsonNode items;
        try {
            items = jsonMapper.readTree(answer).get("items");
        } catch (JacksonException e) {
            return rejectAll(batch, new VerdictError(VerdictErrorEnum.INVALID_JSON, "the answer is not valid JSON"));
        }
        if (items == null || !items.isArray()) {
            return rejectAll(batch,
                    new VerdictError(VerdictErrorEnum.NO_ITEMS, "the answer has no \"items\" array"));
        }

        Map<String, ItemVerdict> verdicts = new HashMap<>();
        List<VerdictError> errors = new ArrayList<>();
        Set<String> answeredIds = new HashSet<>();
        for (JsonNode item : items) {
            String id = text(item, "id").orElse(null);
            if (id == null) {
                errors.add(new VerdictError(VerdictErrorEnum.NO_ID, "an item has no id"));
                continue;
            }
            if (batch.find(id).isEmpty()) {
                errors.add(new VerdictError(VerdictErrorEnum.UNKNOWN_ID, "unknown id \"" + quoted(id) + "\""));
                continue;
            }
            if (!answeredIds.add(id)) {
                errors.add(new VerdictError(VerdictErrorEnum.DUPLICATE_ID, "duplicate item for id " + id));
                verdicts.remove(id);
                continue;
            }
            validItem(id, item, errors).ifPresent(verdict -> verdicts.put(id, verdict));
        }

        Set<String> missingIds = new LinkedHashSet<>(batch.ids());
        missingIds.removeAll(answeredIds);
        return new VerdictCheck(verdicts, errors, missingIds);
    }

    private Optional<ItemVerdict> validItem(String id, JsonNode item, List<VerdictError> errors) {
        Optional<CategoryEnum> category = text(item, "category").flatMap(value -> parse(CategoryEnum.class, value));
        Optional<PriorityEnum> priority = text(item, "priority").flatMap(value -> parse(PriorityEnum.class, value));
        String reason = text(item, "reason").map(String::strip).orElse("");
        int errorsBefore = errors.size();

        if (category.isEmpty()) {
            errors.add(new VerdictError(VerdictErrorEnum.INVALID_CATEGORY, id + ": invalid category"));
        }
        if (priority.isEmpty()) {
            errors.add(new VerdictError(VerdictErrorEnum.INVALID_PRIORITY, id + ": invalid priority"));
        }
        if (reason.isEmpty()) {
            errors.add(new VerdictError(VerdictErrorEnum.EMPTY_REASON, id + ": empty reason"));
        } else if (reason.length() > properties.maxReasonChars()) {
            errors.add(new VerdictError(VerdictErrorEnum.REASON_TOO_LONG,
                    id + ": reason longer than " + properties.maxReasonChars() + " characters"));
        }
        if (category.isPresent() && priority.isPresent()
                && !Classification.isConsistent(priority.get(), category.get())) {
            errors.add(new VerdictError(VerdictErrorEnum.PRIORITY_CATEGORY_MISMATCH,
                    id + ": priority must be NONE exactly when the category is NOT_IMPORTANT"));
        }
        if (errors.size() > errorsBefore) {
            return Optional.empty();
        }
        return Optional.of(new ItemVerdict(category.get(), priority.get(), reason));
    }

    private VerdictCheck rejectAll(ClassificationBatch batch, VerdictError error) {
        return new VerdictCheck(Map.of(), List.of(error), Set.copyOf(batch.ids()));
    }

    private static Optional<String> text(JsonNode item, String field) {
        JsonNode node = item.get(field);
        return node != null && node.isString() ? Optional.of(node.stringValue()) : Optional.empty();
    }

    private static <E extends Enum<E>> Optional<E> parse(Class<E> type, String value) {
        try {
            return Optional.of(Enum.valueOf(type, value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String quoted(String id) {
        String cleaned = id.replaceAll("[^A-Za-z0-9_-]", "?");
        return cleaned.length() > MAX_QUOTED_ID_CHARS ? cleaned.substring(0, MAX_QUOTED_ID_CHARS) + "…" : cleaned;
    }
}
