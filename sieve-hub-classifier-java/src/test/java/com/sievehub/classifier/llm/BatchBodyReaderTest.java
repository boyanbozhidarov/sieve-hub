package com.sievehub.classifier.llm;

import static com.sievehub.classifier.support.TestData.CLOCK;
import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.sievehub.classifier.model.dto.CandidateMessage;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import tools.jackson.databind.json.JsonMapper;

class BatchBodyReaderTest {

    private final PromptRenderer renderer =
            new PromptRenderer(JsonMapper.builder().build(), properties(20, 5), CLOCK);
    private final ClassificationBatch batch = ClassificationBatch.of(List.of(
            new CandidateMessage(message("provider-1"), List.of())));

    @Test
    void readBody_returnsBodyOfBatchItem() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, 5);

        assertThat(reader.readBody("m1")).startsWith(UntrustedContent.OPEN).contains("Body of provider-1");
    }

    @Test
    void readBody_refusesIdsOutsideTheBatch() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, 5);

        assertThat(reader.readBody("m2")).isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.readBody("provider-1")).isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.calls()).isEqualTo(2);
    }

    @Test
    void invalidArgumentsAndUnknownTools_areRefused() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, 5);
        ToolExecutionRequest deleteMail = ToolExecutionRequest.builder().id("c1").name("delete_mail")
                .arguments("{\"id\":\"m1\"}").build();

        assertThat(reader.invalidArguments(new IllegalArgumentException("not json"), null).text())
                .isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.unknownTool(deleteMail).text()).isEqualTo(BatchBodyReader.UNKNOWN_TOOL);
        assertThat(reader.calls()).as("invalid arguments count, invented tools do not").isOne();
    }

    @Test
    void readBody_stopsAfterCallLimit() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, 2);

        reader.readBody("m1");
        reader.invalidArguments(new IllegalArgumentException(), null);

        assertThat(reader.isExhausted()).isTrue();
        assertThat(reader.readBody("m1")).isEqualTo(BatchBodyReader.LIMIT_REACHED);
        assertThat(reader.calls()).isEqualTo(2);
    }
}
