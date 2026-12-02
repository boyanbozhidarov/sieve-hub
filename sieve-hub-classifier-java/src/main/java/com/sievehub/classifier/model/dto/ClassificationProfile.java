package com.sievehub.classifier.model.dto;

import java.util.List;
import java.util.Objects;

/**
 * Per-client settings that shape the classification of that client's mail only.
 *
 * <p>The values are written by the client in the settings UI, so they are length-limited here:
 * they end up in the system prompt.
 *
 * @param mentionHandles   how work tools tag the user (e.g. {@code @jdoe}, {@code @John Doe})
 * @param workToolSignals  extra phrases that mean the user was mentioned or assigned
 * @param personalCriteria free-text personal rules, appended to the shared criteria
 */
public record ClassificationProfile(
        List<String> mentionHandles,
        List<String> workToolSignals,
        String personalCriteria) {

    public static final int MAX_LIST_ENTRIES = 30;
    public static final int MAX_ENTRY_CHARS = 100;
    public static final int MAX_PERSONAL_CRITERIA_CHARS = 2000;

    public ClassificationProfile {
        mentionHandles = checkedList(mentionHandles, "mentionHandles");
        workToolSignals = checkedList(workToolSignals, "workToolSignals");
        Objects.requireNonNull(personalCriteria, "personalCriteria");
        if (personalCriteria.length() > MAX_PERSONAL_CRITERIA_CHARS) {
            throw new IllegalArgumentException(
                    "personalCriteria is longer than " + MAX_PERSONAL_CRITERIA_CHARS + " characters");
        }
    }

    private static List<String> checkedList(List<String> values, String name) {
        Objects.requireNonNull(values, name);
        if (values.size() > MAX_LIST_ENTRIES) {
            throw new IllegalArgumentException(name + " has more than " + MAX_LIST_ENTRIES + " entries");
        }
        for (String value : values) {
            if (value == null || value.isBlank() || value.length() > MAX_ENTRY_CHARS) {
                throw new IllegalArgumentException(
                        name + " entries must be non-blank and at most " + MAX_ENTRY_CHARS + " characters");
            }
        }
        return List.copyOf(values);
    }
}
