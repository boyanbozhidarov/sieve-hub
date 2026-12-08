package com.sievehub.classifier.llm;

import org.jspecify.annotations.Nullable;

import com.sievehub.classifier.model.dto.VerdictCheck;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.guardrail.OutputGuardrail;
import dev.langchain4j.guardrail.OutputGuardrailResult;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Output guardrail of one batch's verdict request. The first answer that breaks the verdict contract
 * (or misses ids) gets one corrective reprompt. After that, missing ids are accepted (they stay
 * pending) but any remaining error rejects the answer. Logs and failure messages carry error kinds
 * only, never the error texts, which may echo model output.
 */
@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class BatchVerdictGuardrail implements OutputGuardrail {

    /** {@code maxRetries} of the output guardrails config counts attempts: the answer plus one reprompt. */
    static final int MAX_ATTEMPTS = 2;

    private final ClassificationBatch batch;
    private final BatchVerdictValidator validator;
    private final PromptRenderer renderer;
    private int attempts;
    private @Nullable VerdictCheck lastCheck;

    @Override
    public OutputGuardrailResult validate(AiMessage responseFromLLM) {
        attempts++;
        String text = responseFromLLM.text();
        VerdictCheck check = validator.check(batch, text == null ? "" : text);
        lastCheck = check;
        if (attempts == 1 && check.needsCorrection()) {
            log.atWarn()
                    .addKeyValue("errorKinds", check.errorCounts())
                    .addKeyValue("missing", check.missingIds().size())
                    .log("Verdict rejected, asking the model for a correction");
            return reprompt("the verdict needs a correction", renderer.correctionRequest(batch, check).singleText());
        }
        if (check.hasErrors()) {
            return fatal("verdict still invalid: " + check.errorCounts());
        }
        return success();
    }

    /** The check of the accepted answer; only valid after the verdict request succeeded. */
    VerdictCheck acceptedCheck() {
        if (lastCheck == null || lastCheck.hasErrors()) {
            throw new IllegalStateException("no accepted verdict");
        }
        return lastCheck;
    }

    /** The errors of the last answer, for a rejected verdict request. */
    VerdictCheck lastCheck() {
        if (lastCheck == null) {
            throw new IllegalStateException("no answer validated yet");
        }
        return lastCheck;
    }

    boolean corrected() {
        return attempts > 1;
    }
}
