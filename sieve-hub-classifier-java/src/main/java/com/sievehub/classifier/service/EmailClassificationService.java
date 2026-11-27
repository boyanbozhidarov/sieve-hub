package com.sievehub.classifier.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.domain.Classification;
import com.sievehub.classifier.domain.ClassificationOutcome;
import com.sievehub.classifier.domain.ClassificationOutcome.Pending;
import com.sievehub.classifier.domain.ClassificationOutcome.Skipped;
import com.sievehub.classifier.domain.ClassificationProfile;
import com.sievehub.classifier.domain.DecidedByEnum;
import com.sievehub.classifier.domain.MailMessage;
import com.sievehub.classifier.domain.MixedClientBatchException;
import com.sievehub.classifier.domain.PendingReasonEnum;
import com.sievehub.classifier.llm.BatchVerdict;
import com.sievehub.classifier.llm.CandidateMessage;
import com.sievehub.classifier.llm.ClassificationBatch;
import com.sievehub.classifier.llm.InvalidModelOutputException;
import com.sievehub.classifier.llm.ItemVerdict;
import com.sievehub.classifier.llm.LlmBatchClassifier;
import com.sievehub.classifier.llm.ModelCallException;
import com.sievehub.classifier.mapper.ClassificationMapper;
import com.sievehub.classifier.rules.PreClassificationRule;
import com.sievehub.classifier.rules.RuleDecision;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailClassificationService {

    private final List<PreClassificationRule> rules;
    private final LlmBatchClassifier batchClassifier;
    private final ClassifierProperties properties;
    private final ClassificationMapper classificationMapper;

    /**
     * Classifies the messages of one client. Messages the model could not decide are returned as
     * pending; they are never dropped.
     *
     * @param profile  the settings of the client the messages belong to
     * @param messages messages of exactly one client
     * @throws MixedClientBatchException when the messages belong to more than one client
     */
    public ClassificationOutcome classify(ClassificationProfile profile, List<MailMessage> messages) {
        requireSingleClient(messages);

        List<Classification> classified = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        List<Pending> pending = new ArrayList<>();
        List<CandidateMessage> candidates = new ArrayList<>();

        for (MailMessage message : messages) {
            applyRules(message, skipped, candidates);
        }
        for (int from = 0; from < candidates.size(); from += properties.batchSize()) {
            List<CandidateMessage> chunk =
                    candidates.subList(from, Math.min(from + properties.batchSize(), candidates.size()));
            classifyBatch(profile, ClassificationBatch.of(chunk), classified, pending);
        }
        return new ClassificationOutcome(classified, skipped, pending);
    }

    private void applyRules(MailMessage message, List<Skipped> skipped, List<CandidateMessage> candidates) {
        List<String> hints = new ArrayList<>();
        for (PreClassificationRule rule : rules) {
            switch (rule.evaluate(message)) {
                case RuleDecision.Skip skip -> {
                    skipped.add(new Skipped(message.messageId(), skip.reason()));
                    return;
                }
                case RuleDecision.Hint hint -> hints.add(hint.text());
                case RuleDecision.Continue ignored -> {
                }
            }
        }
        candidates.add(new CandidateMessage(message, hints));
    }

    private void classifyBatch(ClassificationProfile profile, ClassificationBatch batch,
                               List<Classification> classified, List<Pending> pending) {
        BatchVerdict verdict;
        try {
            verdict = batchClassifier.classify(profile, batch);
        } catch (ModelCallException e) {
            log.warn("Model call failed for a batch of {} messages, they stay pending", batch.size(), e);
            markAllPending(batch, PendingReasonEnum.MODEL_ERROR, pending);
            return;
        } catch (InvalidModelOutputException e) {
            log.warn("Invalid model output for a batch of {} messages, they stay pending: {}",
                    batch.size(), e.getMessage());
            markAllPending(batch, PendingReasonEnum.INVALID_OUTPUT, pending);
            return;
        }

        for (ClassificationBatch.Item item : batch.items()) {
            String messageId = item.message().messageId();
            ItemVerdict itemVerdict = verdict.verdicts().get(item.id());
            if (itemVerdict == null) {
                pending.add(new Pending(messageId, PendingReasonEnum.MISSING_VERDICT));
            } else {
                classified.add(classificationMapper.toClassification(messageId, itemVerdict, DecidedByEnum.LOCAL_MODEL,
                        properties.llm().model()));
            }
        }
    }

    private static void markAllPending(ClassificationBatch batch, PendingReasonEnum reason, List<Pending> pending) {
        batch.items().forEach(item -> pending.add(new Pending(item.message().messageId(), reason)));
    }

    private static void requireSingleClient(List<MailMessage> messages) {
        long clients = messages.stream().map(MailMessage::clientId).distinct().count();
        if (clients > 1) {
            throw new MixedClientBatchException();
        }
    }
}
