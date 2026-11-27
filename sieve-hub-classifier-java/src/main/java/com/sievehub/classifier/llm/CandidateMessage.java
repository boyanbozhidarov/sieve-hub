package com.sievehub.classifier.llm;

import java.util.List;
import java.util.Objects;

import com.sievehub.classifier.domain.MailMessage;

/** A message that passed the rules and goes to the model, with the hints the rules added. */
public record CandidateMessage(MailMessage message, List<String> hints) {

    public CandidateMessage {
        Objects.requireNonNull(message, "message");
        hints = List.copyOf(hints);
    }
}
