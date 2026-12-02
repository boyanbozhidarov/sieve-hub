package com.sievehub.classifier.rules;

import org.springframework.stereotype.Component;

import com.sievehub.classifier.model.dto.MailMessage;
import com.sievehub.classifier.model.enums.SkipReasonEnum;

/** The user's own messages (e.g. their replies in a thread) are never classified. */
@Component
public class OwnMessageRule implements PreClassificationRule {

    @Override
    public RuleDecision evaluate(MailMessage message) {
        return message.threadContext().ownMessage()
                ? new RuleDecision.Skip(SkipReasonEnum.OWN_MESSAGE)
                : RuleDecision.CONTINUE;
    }
}
