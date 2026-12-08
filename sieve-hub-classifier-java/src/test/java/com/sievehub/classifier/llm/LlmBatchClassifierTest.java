package com.sievehub.classifier.llm;

import static com.sievehub.classifier.support.TestData.CLIENT_A;
import static com.sievehub.classifier.support.TestData.CLOCK;
import static com.sievehub.classifier.support.TestData.MAILBOX;
import static com.sievehub.classifier.support.TestData.PROFILE;
import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.exception.InvalidModelOutputException;
import com.sievehub.classifier.exception.ModelCallException;
import com.sievehub.classifier.model.dto.BatchVerdict;
import com.sievehub.classifier.model.dto.CandidateMessage;
import com.sievehub.classifier.model.dto.ItemVerdict;
import com.sievehub.classifier.model.dto.MailMessage;
import com.sievehub.classifier.model.dto.ThreadContext;
import com.sievehub.classifier.model.enums.CategoryEnum;
import com.sievehub.classifier.model.enums.FolderRoleEnum;
import com.sievehub.classifier.model.enums.PriorityEnum;
import com.sievehub.classifier.support.LogCapture;
import com.sievehub.classifier.support.ScriptedChatModel;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import tools.jackson.databind.json.JsonMapper;

/** One scripted reply per model round trip, including the reply that ends the tool phase. */
class LlmBatchClassifierTest {

    private static final String VALID_TWO = """
            {"items":[
              {"id":"m1","category":"ORDERS_AND_DELIVERIES","priority":"NORMAL","reason":"Order shipped."},
              {"id":"m2","category":"NOT_IMPORTANT","priority":"NONE","reason":"Promotion."}]}""";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final ScriptedChatModel model = new ScriptedChatModel();
    private final ClassificationBatch batch = ClassificationBatch.of(List.of(
            new CandidateMessage(message("a"), List.of()),
            new CandidateMessage(message("b"), List.of())));

    @Test
    void classify_readsBodiesInToolPhaseThenAsksForSchemaAnswerWithoutTools() {
        model.toolCalls("m1").text("READY").text(VALID_TWO);

        BatchVerdict verdict = classifier(5).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).containsEntry("m1",
                new ItemVerdict(CategoryEnum.ORDERS_AND_DELIVERIES, PriorityEnum.NORMAL, "Order shipped."));
        assertThat(verdict.missingIds()).isEmpty();

        List<ChatRequest> requests = model.requests();
        assertThat(requests).hasSize(3);
        assertThat(requests.get(0).toolSpecifications()).singleElement()
                .satisfies(tool -> assertThat(tool.name()).isEqualTo(BatchBodyReader.TOOL_NAME));
        assertThat(requests.get(0).responseFormat()).isNull();
        assertThat(requests.get(2).toolSpecifications()).isNullOrEmpty();
        assertThat(requests.get(2).responseFormat()).isNotNull();
        assertThat(requests.get(2).responseFormat().type()).isEqualTo(ResponseFormatType.JSON);
        assertThat(requests.get(2).responseFormat().jsonSchema().rootElement().toString())
                .contains("ORDERS_AND_DELIVERIES", "NONE");

        List<ChatMessage> finalMessages = requests.get(2).messages();
        assertThat(finalMessages).anySatisfy(message -> assertThat(message)
                .isInstanceOfSatisfying(ToolExecutionResultMessage.class,
                        result -> assertThat(result.text()).contains("Body of a")));
        assertThat(finalMessages.getLast()).isInstanceOfSatisfying(UserMessage.class,
                user -> assertThat(user.singleText()).contains("m1, m2"));
    }

    @Test
    void classify_retriesOnceWithTheErrorsWhenAnswerIsInvalid() {
        model.text("READY").text("not json").text(VALID_TWO);

        BatchVerdict verdict = classifier(5).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        ChatRequest retry = model.requests().get(2);
        assertThat(retry.responseFormat()).isNotNull();
        assertThat(((UserMessage) retry.messages().getLast()).singleText())
                .contains("the answer is not valid JSON");
    }

    @Test
    void classify_failsWhenAnswerIsStillInvalidAfterRetry() {
        model.text("READY").text("not json").text("{\"items\":[{\"id\":\"m9\"}]}");

        assertThatThrownBy(() -> classifier(5).classify(PROFILE, batch))
                .isInstanceOf(InvalidModelOutputException.class)
                .hasMessageContaining("UNKNOWN_ID");
        assertThat(model.requests()).as("exactly one corrective retry").hasSize(3);
    }

    @Test
    void classify_logsErrorKindsButNeverModelProducedText() {
        model.text("READY").text("{\"items\":[{\"id\":\"Invoice_ACME_4711\"}]}")
                .text("{\"items\":[{\"id\":\"Invoice_ACME_4711\"}]}");

        try (LogCapture logs = LogCapture.start()) {
            assertThatThrownBy(() -> classifier(5).classify(PROFILE, batch))
                    .isInstanceOf(InvalidModelOutputException.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("Invoice"));

            assertThat(logs.render()).contains("UNKNOWN_ID").doesNotContain("Invoice");
        }
        assertThat(((UserMessage) model.requests().get(2).messages().getLast()).singleText())
                .as("the reprompt still names the offending id")
                .contains("Invoice_ACME_4711");
    }

    @Test
    void classify_logsBatchSummaryWithTokensAndCost() {
        model.text("READY").text(VALID_TWO);

        try (LogCapture logs = LogCapture.start()) {
            classifier(5).classify(PROFILE, batch);

            assertThat(logs.events(event -> event.getFormattedMessage().equals("Classified batch")))
                    .singleElement()
                    .satisfies(event -> {
                        assertThat(LogCapture.hasKeyValue(event, "model", "test-model")).isTrue();
                        assertThat(LogCapture.hasKeyValue(event, "inputTokens", 20)).isTrue();
                        // 20 input tokens at 1.00 + 10 output tokens at 2.00 USD per million
                        assertThat(LogCapture.hasKeyValue(event, "costUsd", "0.00004")).isTrue();
                    });
        }
    }

    @Test
    void classify_returnsMissingIdsWhenRetryStillOmitsThem() {
        String onlyFirst = """
                {"items":[{"id":"m1","category":"FINANCE","priority":"HIGH","reason":"Invoice."}]}""";
        model.text("READY").text(onlyFirst).text(onlyFirst);

        BatchVerdict verdict = classifier(5).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).containsOnlyKeys("m1");
        assertThat(verdict.missingIds()).containsExactly("m2");
    }

    @Test
    void classify_answersCallsOverTheLimitWithLimitReached() {
        model.toolCalls("m1", "m2").toolCalls("m1").text("READY").text(VALID_TWO);

        BatchVerdict verdict = classifier(2).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        assertThat(toolResults(model.requests().get(2))).last().isEqualTo(BatchBodyReader.LIMIT_REACHED);
    }

    @Test
    void classify_answersInventedToolsAndMalformedArgumentsWithoutFailing() {
        model.rawToolCall("delete_mail", "{\"id\":\"m1\"}").rawToolCall("read_body", "not json")
                .text("READY").text(VALID_TWO);

        BatchVerdict verdict = classifier(5).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        assertThat(toolResults(model.requests().get(2)))
                .containsExactly(BatchBodyReader.UNKNOWN_TOOL, BatchBodyReader.UNKNOWN_ID);
    }

    @Test
    void classify_withoutToolCallsAllowed_skipsTheToolPhase() {
        model.text(VALID_TWO);

        BatchVerdict verdict = classifier(0).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        assertThat(model.requests()).singleElement()
                .satisfies(request -> assertThat(request.toolSpecifications()).isNullOrEmpty());
    }

    @Test
    void classify_doesNotTreatMailContentAsPromptTemplate() {
        MailMessage templated = new MailMessage("t", CLIENT_A, MAILBOX, FolderRoleEnum.INBOX, "a@example.com",
                "user@example.com", "Hello {{name}}", OffsetDateTime.parse("2026-11-26T10:00:00Z"),
                "Body {{it}}", ThreadContext.NONE);
        ClassificationBatch single = ClassificationBatch.of(List.of(new CandidateMessage(templated, List.of())));
        model.text("READY").text("""
                {"items":[{"id":"m1","category":"NOT_IMPORTANT","priority":"NONE","reason":"Greeting."}]}""");

        classifier(5).classify(PROFILE, single);

        assertThat(model.requests().getFirst().messages()).anySatisfy(message -> assertThat(message)
                .isInstanceOfSatisfying(UserMessage.class,
                        user -> assertThat(user.singleText()).contains("Hello {{name}}")));
    }

    @Test
    void classify_wrapsProviderFailures() {
        model.failure(new IllegalStateException("503 GPU in use"));

        assertThatThrownBy(() -> classifier(5).classify(PROFILE, batch)).isInstanceOf(ModelCallException.class);
    }

    private static List<String> toolResults(ChatRequest request) {
        return request.messages().stream()
                .filter(ToolExecutionResultMessage.class::isInstance)
                .map(message -> ((ToolExecutionResultMessage) message).text())
                .toList();
    }

    private LlmBatchClassifier classifier(int maxToolCalls) {
        ClassifierProperties properties = properties(20, maxToolCalls);
        PromptRenderer renderer = new PromptRenderer(jsonMapper, properties, CLOCK);
        return new LlmBatchClassifier(model, renderer, new BatchVerdictValidator(jsonMapper, properties),
                properties);
    }
}
