package com.sievehub.classifier.llm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.sievehub.classifier.model.dto.CandidateMessage;
import com.sievehub.classifier.model.dto.MailMessage;

/**
 * Messages sent to the model in one request. Each message gets an opaque id ({@code m1}, {@code m2}, …)
 * that is only valid within this batch; the model never sees provider ids.
 */
public final class ClassificationBatch {

    private final Map<String, Item> itemsById;

    private ClassificationBatch(Map<String, Item> itemsById) {
        this.itemsById = Collections.unmodifiableMap(itemsById);
    }

    public static ClassificationBatch of(List<CandidateMessage> candidates) {
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("A batch needs at least one message");
        }
        Map<String, Item> items = new LinkedHashMap<>();
        for (CandidateMessage candidate : candidates) {
            String id = "m" + (items.size() + 1);
            items.put(id, new Item(id, candidate.message(), candidate.hints()));
        }
        return new ClassificationBatch(items);
    }

    public List<Item> items() {
        return new ArrayList<>(itemsById.values());
    }

    public List<String> ids() {
        return new ArrayList<>(itemsById.keySet());
    }

    public Optional<Item> find(String id) {
        return Optional.ofNullable(itemsById.get(id));
    }

    public int size() {
        return itemsById.size();
    }

    public record Item(String id, MailMessage message, List<String> hints) {
    }
}
