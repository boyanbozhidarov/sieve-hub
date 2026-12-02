package com.sievehub.classifier.rules;

import org.springframework.stereotype.Component;

import com.sievehub.classifier.model.dto.MailMessage;

/** A new message in a conversation that was already judged important gets that verdict as context. */
@Component
public class ImportantThreadHintRule implements PreClassificationRule {

    @Override
    public RuleDecision evaluate(MailMessage message) {
        return message.threadContext().findImportantVerdict()
                .<RuleDecision>map(verdict -> new RuleDecision.Hint(
                        "new message in a conversation already judged important ("
                                + verdict.category() + ", " + verdict.priority() + ": " + verdict.reason() + ")"))
                .orElse(RuleDecision.CONTINUE);
    }
}
