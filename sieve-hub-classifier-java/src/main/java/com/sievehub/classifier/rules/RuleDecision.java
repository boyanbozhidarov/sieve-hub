package com.sievehub.classifier.rules;

import java.util.Objects;

import com.sievehub.classifier.model.enums.SkipReasonEnum;

/** What a {@link PreClassificationRule} decided about one message. */
public sealed interface RuleDecision {

    RuleDecision CONTINUE = new Continue();

    /** The rule has nothing to say; the message goes on to the model. */
    record Continue() implements RuleDecision {
    }

    /** The message is not classified at all. */
    record Skip(SkipReasonEnum reason) implements RuleDecision {
        public Skip {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** Context for the model. A hint never decides the verdict. */
    record Hint(String text) implements RuleDecision {
        public Hint {
            Objects.requireNonNull(text, "text");
        }
    }
}
