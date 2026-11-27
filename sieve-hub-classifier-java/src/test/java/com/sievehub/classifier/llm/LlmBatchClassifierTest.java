package com.sievehub.classifier.llm;

import static com.sievehub.classifier.support.TestData.CLOCK;
import static com.sievehub.classifier.support.TestData.PROFILE;
import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.domain.CategoryEnum;
import com.sievehub.classifier.domain.PriorityEnum;
import com.sievehub.classifier.support.ScriptedChatModel;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import tools.jackson.databind.json.JsonMapper;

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
        assertThat(requests.get(0).toolSpecifications()).containsExactly(BatchBodyReader.SPECIFICATION);
        assertThat(requests.get(0).responseFormat()).isNull();
        assertThat(requests.get(2).toolSpecifications()).isNullOrEmpty();
        assertThat(requests.get(2).responseFormat()).isEqualTo(LlmBatchClassifier.VERDICT_FORMAT);

        List<ChatMessage> finalMessages = requests.get(2).messages();
        assertThat(finalMessages).anySatisfy(message -> assertThat(message)
                .isInstanceOfSatisfying(ToolExecutionResultMessage.class,
                        result -> assertThat(result.text()).contains("Body of a")));
        assertThat(finalMessages.getLast()).isInstanceOfSatisfying(UserMessage.class,
                user -> assertThat(user.singleText()).contains("m1, m2"));
        assertThat(finalMessages).noneMatch(message -> message instanceof AiMessage ai && "READY".equals(ai.text()));
    }

    @Test
    void classify_retriesOnceWithTheErrorsWhenAnswerIsInvalid() {
        model.text("READY").text("not json").text(VALID_TWO);

        BatchVerdict verdict = classifier(5).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        ChatRequest retry = model.requests().get(2);
        assertThat(retry.responseFormat()).isEqualTo(LlmBatchClassifier.VERDICT_FORMAT);
        assertThat(((UserMessage) retry.messages().getLast()).singleText())
                .contains("the answer is not valid JSON");
    }

    @Test
    void classify_failsWhenAnswerIsStillInvalidAfterRetry() {
        model.text("READY").text("not json").text("{\"items\":[{\"id\":\"m9\"}]}");

        assertThatThrownBy(() -> classifier(5).classify(PROFILE, batch))
                .isInstanceOf(InvalidModelOutputException.class)
                .hasMessageContaining("unknown id");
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
    void classify_endsToolPhaseWhenCallLimitIsReached() {
        model.toolCalls("m1", "m2").text(VALID_TWO);

        BatchVerdict verdict = classifier(2).classify(PROFILE, batch);

        assertThat(verdict.verdicts()).hasSize(2);
        assertThat(model.requests()).hasSize(2);
        assertThat(model.requests().get(1).responseFormat()).isEqualTo(LlmBatchClassifier.VERDICT_FORMAT);
    }

    @Test
    void classify_wrapsProviderFailures() {
        model.failure(new IllegalStateException("503 GPU in use"));

        assertThatThrownBy(() -> classifier(5).classify(PROFILE, batch)).isInstanceOf(ModelCallException.class);
    }

    private LlmBatchClassifier classifier(int maxToolCalls) {
        ClassifierProperties properties = properties(20, maxToolCalls);
        PromptRenderer renderer = new PromptRenderer(jsonMapper, properties, CLOCK);
        return new LlmBatchClassifier(model, renderer, new BatchVerdictValidator(jsonMapper, properties),
                jsonMapper, properties);
    }
}
