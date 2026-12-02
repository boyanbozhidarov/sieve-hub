package com.sievehub.classifier.rules;

import com.sievehub.classifier.model.dto.MailMessage;

/**
 * Deterministic rule applied to every message before the model sees it.
 *
 * <p>Rules may skip a message or add a hint, but the sender alone must never decide importance.
 */
public interface PreClassificationRule {

    RuleDecision evaluate(MailMessage message);
}
