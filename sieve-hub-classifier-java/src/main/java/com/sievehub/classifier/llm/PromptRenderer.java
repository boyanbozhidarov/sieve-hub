package com.sievehub.classifier.llm;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.sievehub.classifier.config.ClassifierProperties;
import com.sievehub.classifier.model.dto.ClassificationProfile;
import com.sievehub.classifier.model.dto.MailMessage;
import com.sievehub.classifier.model.dto.VerdictCheck;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import tools.jackson.databind.json.JsonMapper;

/** Renders the prompts of a classification conversation. All mail content goes through {@link UntrustedContent}. */
@Component
public class PromptRenderer {

    static final int MAX_HEADER_CHARS = 300;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final JsonMapper jsonMapper;
    private final ClassifierProperties properties;
    private final Clock clock;
    private final String systemTemplate;
    private final String criteria;

    public PromptRenderer(JsonMapper jsonMapper, ClassifierProperties properties, Clock clock) {
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.clock = clock;
        this.systemTemplate = readResource("prompts/system.md");
        this.criteria = readResource("prompts/criteria.md");
    }

    public SystemMessage systemMessage(ClassificationProfile profile) {
        Map<String, String> values = Map.of(
                "today", LocalDate.now(clock).toString(),
                "criteria", criteria.strip(),
                "handles", joinOrNone(profile.mentionHandles()),
                "work_signals", joinOrNone(profile.workToolSignals()),
                "personal_criteria", personalCriteria(profile.personalCriteria()));
        return SystemMessage.from(substitute(systemTemplate, values));
    }

    public UserMessage batchMessage(ClassificationBatch batch) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (ClassificationBatch.Item item : batch.items()) {
            rows.add(row(item));
        }
        String json = jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(rows);
        return UserMessage.from("Messages to classify:\n" + UntrustedContent.envelope(json));
    }

    public String toolResult(ClassificationBatch.Item item) {
        MailMessage message = item.message();
        String text = "From: " + message.from() + "\n"
                + "To: " + message.to() + "\n"
                + "Date: " + message.receivedAt() + "\n"
                + "Subject: " + message.subject() + "\n\n"
                + message.bodyText();
        return UntrustedContent.envelope(UntrustedContent.clean(text, properties.bodyMaxChars()));
    }

    public UserMessage finalAnswerRequest(ClassificationBatch batch) {
        return UserMessage.from("Now give the final answer as JSON, one item for each of these ids: "
                + String.join(", ", batch.ids()) + ".");
    }

    public UserMessage correctionRequest(ClassificationBatch batch, VerdictCheck check) {
        StringBuilder text = new StringBuilder("Your answer was rejected:\n");
        check.errors().forEach(error -> text.append("- ").append(error.text()).append('\n'));
        if (!check.missingIds().isEmpty()) {
            text.append("- no item for ids: ").append(String.join(", ", check.missingIds())).append('\n');
        }
        text.append("Reply again with the complete JSON, one item for each of these ids: ")
                .append(String.join(", ", batch.ids())).append('.');
        return UserMessage.from(text.toString());
    }

    private Map<String, String> row(ClassificationBatch.Item item) {
        MailMessage message = item.message();
        Map<String, String> row = new LinkedHashMap<>();
        row.put("id", item.id());
        row.put("folder", message.folderRole().name().toLowerCase(Locale.ROOT));
        row.put("from", header(message.from()));
        row.put("to", header(message.to()));
        row.put("subject", header(message.subject()));
        row.put("date", message.receivedAt().toString());
        row.put("snippet", snippet(message.bodyText()));
        if (!item.hints().isEmpty()) {
            row.put("hint", UntrustedContent.clean(String.join("; ", item.hints()), MAX_HEADER_CHARS));
        }
        return row;
    }

    private String header(String value) {
        return UntrustedContent.clean(value, MAX_HEADER_CHARS);
    }

    private String snippet(String body) {
        String collapsed = WHITESPACE.matcher(body).replaceAll(" ").strip();
        return UntrustedContent.clean(collapsed, properties.snippetChars());
    }

    private static String personalCriteria(String personalCriteria) {
        if (personalCriteria.isBlank()) {
            return "";
        }
        return "- Personal rules of the user (they refine the criteria above):\n"
                + UntrustedContent.clean(personalCriteria.strip(), ClassificationProfile.MAX_PERSONAL_CRITERIA_CHARS);
    }

    private static String joinOrNone(List<String> values) {
        return values.isEmpty() ? "(none)" : String.join(", ", values);
    }

    /** Single-pass substitution, so placeholders inside inserted values are never expanded. */
    private static String substitute(String template, Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            if (value == null) {
                throw new IllegalStateException("No value for prompt placeholder " + matcher.group(1));
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String readResource(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
