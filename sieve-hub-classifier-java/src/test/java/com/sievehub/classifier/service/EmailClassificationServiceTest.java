package com.sievehub.classifier.service;

import static com.sievehub.classifier.support.TestData.CLIENT_A;
import static com.sievehub.classifier.support.TestData.CLIENT_B;
import static com.sievehub.classifier.support.TestData.PROFILE;
import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

import com.sievehub.classifier.exception.InvalidModelOutputException;
import com.sievehub.classifier.exception.MixedClientBatchException;
import com.sievehub.classifier.exception.ModelCallException;
import com.sievehub.classifier.llm.ClassificationBatch;
import com.sievehub.classifier.llm.LlmBatchClassifier;
import com.sievehub.classifier.mapper.ClassificationMapper;
import com.sievehub.classifier.model.dto.BatchVerdict;
import com.sievehub.classifier.model.dto.ClassificationOutcome;
import com.sievehub.classifier.model.dto.ClassificationOutcome.Pending;
import com.sievehub.classifier.model.dto.ClassificationOutcome.Skipped;
import com.sievehub.classifier.model.dto.ItemVerdict;
import com.sievehub.classifier.model.dto.MailMessage;
import com.sievehub.classifier.model.dto.ThreadContext;
import com.sievehub.classifier.model.dto.ThreadVerdict;
import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.DecidedByEnum;
import com.sievehub.classifier.model.enums.PendingReasonEnum;
import com.sievehub.classifier.model.enums.VerdictErrorEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;
import com.sievehub.classifier.model.enums.SkipReasonEnum;
import com.sievehub.classifier.rules.ImportantThreadHintRule;
import com.sievehub.classifier.rules.OwnMessageRule;

class EmailClassificationServiceTest {

    private static final ItemVerdict FINANCE = new ItemVerdict(CategoryEnum.FINANCE, PriorityEnum.HIGH, "Invoice.");

    private final LlmBatchClassifier batchClassifier = mock(LlmBatchClassifier.class);
    private final EmailClassificationService service = new EmailClassificationService(
            List.of(new OwnMessageRule(), new ImportantThreadHintRule()), batchClassifier, properties(2, 5),
            Mappers.getMapper(ClassificationMapper.class));

    @Test
    void classify_rejectsMessagesOfSeveralClients() {
        List<MailMessage> messages = List.of(
                message("a", CLIENT_A, ThreadContext.NONE), message("b", CLIENT_B, ThreadContext.NONE));

        assertThatThrownBy(() -> service.classify(PROFILE, messages)).isInstanceOf(MixedClientBatchException.class);
        verify(batchClassifier, never()).classify(any(), any());
    }

    @Test
    void classify_splitsIntoBatchesAndMapsVerdictsBackToMessageIds() {
        when(batchClassifier.classify(eq(PROFILE), any())).thenAnswer(invocation -> allFinance(invocation.getArgument(1)));

        ClassificationOutcome outcome = service.classify(PROFILE,
                List.of(message("a"), message("b"), message("c"), message("d"), message("e")));

        ArgumentCaptor<ClassificationBatch> batches = ArgumentCaptor.forClass(ClassificationBatch.class);
        verify(batchClassifier, org.mockito.Mockito.times(3)).classify(eq(PROFILE), batches.capture());
        assertThat(batches.getAllValues()).extracting(ClassificationBatch::size).containsExactly(2, 2, 1);
        assertThat(outcome.classified()).extracting(c -> c.messageId()).containsExactly("a", "b", "c", "d", "e");
        assertThat(outcome.classified().getFirst().decidedBy()).isEqualTo(DecidedByEnum.MODEL);
        assertThat(outcome.classified().getFirst().model()).isEqualTo("test-model");
    }

    @Test
    void classify_skipsOwnMessagesAndPassesThreadHints() {
        ThreadVerdict earlier = new ThreadVerdict(PriorityEnum.HIGH, CategoryEnum.CORRESPONDENCE, "Client asks for a quote.");
        MailMessage own = message("own", CLIENT_A, new ThreadContext(true, earlier));
        MailMessage reply = message("reply", CLIENT_A, new ThreadContext(false, earlier));
        when(batchClassifier.classify(eq(PROFILE), any())).thenAnswer(invocation -> allFinance(invocation.getArgument(1)));

        ClassificationOutcome outcome = service.classify(PROFILE, List.of(own, reply));

        assertThat(outcome.skipped()).containsExactly(new Skipped("own", SkipReasonEnum.OWN_MESSAGE));
        ArgumentCaptor<ClassificationBatch> batch = ArgumentCaptor.forClass(ClassificationBatch.class);
        verify(batchClassifier).classify(eq(PROFILE), batch.capture());
        assertThat(batch.getValue().items()).singleElement().satisfies(item -> assertThat(item.hints())
                .containsExactly("new message in a conversation already judged important "
                        + "(CORRESPONDENCE, HIGH: Client asks for a quote.)"));
    }

    @Test
    void classify_keepsMessagesPendingWhenModelFailsOrAnswersInvalidly() {
        when(batchClassifier.classify(eq(PROFILE), any()))
                .thenThrow(new ModelCallException(new IllegalStateException()))
                .thenThrow(new InvalidModelOutputException(Map.of(VerdictErrorEnum.INVALID_JSON, 1)));

        ClassificationOutcome outcome = service.classify(PROFILE,
                List.of(message("a"), message("b"), message("c")));

        assertThat(outcome.classified()).isEmpty();
        assertThat(outcome.pending()).containsExactly(
                new Pending("a", PendingReasonEnum.MODEL_ERROR),
                new Pending("b", PendingReasonEnum.MODEL_ERROR),
                new Pending("c", PendingReasonEnum.INVALID_OUTPUT));
    }

    @Test
    void classify_keepsMessagesWithoutVerdictPending() {
        when(batchClassifier.classify(eq(PROFILE), any()))
                .thenReturn(new BatchVerdict(Map.of("m1", FINANCE), Set.of("m2")));

        ClassificationOutcome outcome = service.classify(PROFILE, List.of(message("a"), message("b")));

        assertThat(outcome.classified()).extracting(c -> c.messageId()).containsExactly("a");
        assertThat(outcome.pending()).containsExactly(new Pending("b", PendingReasonEnum.MISSING_VERDICT));
    }

    private static BatchVerdict allFinance(ClassificationBatch batch) {
        Map<String, ItemVerdict> verdicts = new HashMap<>();
        batch.ids().forEach(id -> verdicts.put(id, FINANCE));
        return new BatchVerdict(verdicts, Set.of());
    }
}
