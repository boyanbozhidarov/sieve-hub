package com.sievehub.classifier.llm;

import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.sievehub.classifier.model.dto.CandidateMessage;
import com.sievehub.classifier.model.dto.ItemVerdict;
import com.sievehub.classifier.model.dto.VerdictCheck;
import com.sievehub.classifier.model.dto.VerdictError;
import com.sievehub.classifier.model.enums.VerdictErrorEnum;
import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;

import tools.jackson.databind.json.JsonMapper;

class BatchVerdictValidatorTest {

    private final BatchVerdictValidator validator =
            new BatchVerdictValidator(JsonMapper.builder().build(), properties(20, 5));
    private final ClassificationBatch batch = ClassificationBatch.of(List.of(
            new CandidateMessage(message("a"), List.of()),
            new CandidateMessage(message("b"), List.of())));

    @Test
    void check_acceptsCompleteValidAnswer() {
        VerdictCheck check = validator.check(batch, """
                {"items":[
                  {"id":"m1","category":"FINANCE","priority":"HIGH","reason":"Invoice to pay."},
                  {"id":"m2","category":"NOT_IMPORTANT","priority":"NONE","reason":"Newsletter."}]}""");

        assertThat(check.needsCorrection()).isFalse();
        assertThat(check.verdicts()).containsEntry("m1", new ItemVerdict(CategoryEnum.FINANCE, PriorityEnum.HIGH, "Invoice to pay."));
    }

    @Test
    void check_reportsMissingIds() {
        VerdictCheck check = validator.check(batch, """
                {"items":[{"id":"m1","category":"FINANCE","priority":"HIGH","reason":"Invoice."}]}""");

        assertThat(check.hasErrors()).isFalse();
        assertThat(check.missingIds()).containsExactly("m2");
        assertThat(check.needsCorrection()).isTrue();
    }

    @Test
    void check_rejectsUnknownAndDuplicateIds() {
        VerdictCheck check = validator.check(batch, """
                {"items":[
                  {"id":"m1","category":"FINANCE","priority":"HIGH","reason":"Invoice."},
                  {"id":"m1","category":"FINANCE","priority":"HIGH","reason":"Invoice."},
                  {"id":"m2","category":"FINANCE","priority":"HIGH","reason":"Invoice."},
                  {"id":"provider-<secret>","category":"FINANCE","priority":"HIGH","reason":"x"}]}""");

        assertThat(check.errors()).extracting(VerdictError::text)
                .containsExactly("duplicate item for id m1", "unknown id \"provider-?secret?\"");
        assertThat(check.errorCounts()).containsExactly(
                entry(VerdictErrorEnum.UNKNOWN_ID, 1), entry(VerdictErrorEnum.DUPLICATE_ID, 1));
        assertThat(check.verdicts()).containsOnlyKeys("m2");
    }

    @Test
    void check_rejectsInconsistentPriorityInvalidEnumsAndBadReasons() {
        VerdictCheck check = validator.check(batch, """
                {"items":[
                  {"id":"m1","category":"NOT_IMPORTANT","priority":"HIGH","reason":"x"},
                  {"id":"m2","category":"WHATEVER","priority":"NONE","reason":"%s"}]}"""
                .formatted("r".repeat(121)));

        assertThat(check.errors()).extracting(VerdictError::text).containsExactly(
                "m1: priority must be NONE exactly when the category is NOT_IMPORTANT",
                "m2: invalid category",
                "m2: reason longer than 120 characters");
        assertThat(check.verdicts()).isEmpty();
        assertThat(check.missingIds()).isEmpty();
    }

    @Test
    void check_rejectsNonJsonAndWrongShape() {
        assertThat(validator.check(batch, "Sure! Here it is").errors())
                .containsExactly(new VerdictError(VerdictErrorEnum.INVALID_JSON, "the answer is not valid JSON"));
        assertThat(validator.check(batch, "{\"verdicts\":[]}").errors())
                .containsExactly(new VerdictError(VerdictErrorEnum.NO_ITEMS, "the answer has no \"items\" array"));
        assertThat(validator.check(batch, "").missingIds()).containsExactlyInAnyOrder("m1", "m2");
    }
}
