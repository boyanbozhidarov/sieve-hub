package com.sievehub.classifier.llm;

import static com.sievehub.classifier.support.TestData.CLOCK;
import static com.sievehub.classifier.support.TestData.message;
import static com.sievehub.classifier.support.TestData.properties;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import tools.jackson.databind.json.JsonMapper;

class BatchBodyReaderTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final PromptRenderer renderer = new PromptRenderer(jsonMapper, properties(20, 5), CLOCK);
    private final ClassificationBatch batch = ClassificationBatch.of(List.of(
            new CandidateMessage(message("provider-1"), List.of())));

    @Test
    void execute_returnsBodyOfBatchItem() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, jsonMapper, 5);

        String result = reader.execute(call("read_body", "{\"id\":\"m1\"}")).text();

        assertThat(result).startsWith(UntrustedContent.OPEN).contains("Body of provider-1");
    }

    @Test
    void execute_refusesIdsOutsideTheBatchAndMalformedArguments() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, jsonMapper, 5);

        assertThat(reader.execute(call("read_body", "{\"id\":\"m2\"}")).text()).isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.execute(call("read_body", "{\"id\":\"provider-1\"}")).text()).isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.execute(call("read_body", "not json")).text()).isEqualTo(BatchBodyReader.UNKNOWN_ID);
        assertThat(reader.execute(call("delete_mail", "{\"id\":\"m1\"}")).text()).isEqualTo(BatchBodyReader.UNKNOWN_TOOL);
    }

    @Test
    void execute_stopsAfterCallLimit() {
        BatchBodyReader reader = new BatchBodyReader(batch, renderer, jsonMapper, 2);

        reader.execute(call("read_body", "{\"id\":\"m1\"}"));
        reader.execute(call("read_body", "{\"id\":\"m1\"}"));

        assertThat(reader.isExhausted()).isTrue();
        assertThat(reader.execute(call("read_body", "{\"id\":\"m1\"}")).text()).isEqualTo(BatchBodyReader.LIMIT_REACHED);
        assertThat(reader.calls()).isEqualTo(2);
    }

    private static ToolExecutionRequest call(String name, String arguments) {
        return ToolExecutionRequest.builder().id("c1").name(name).arguments(arguments).build();
    }
}
