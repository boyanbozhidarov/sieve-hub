package com.sievehub.classifier.llm;

import java.util.regex.Pattern;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Prepares third-party text (mail headers and bodies) for the prompt.
 *
 * <p>Mail content is placed inside {@value #OPEN} / {@value #CLOSE} blocks that the system prompt
 * declares as data. Markers inside the content are neutralised, so a message cannot close the
 * block and continue as instructions. Control and invisible formatting characters are removed.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UntrustedContent {

    public static final String OPEN = "<untrusted_email_data>";
    public static final String CLOSE = "</untrusted_email_data>";

    static final String REMOVED_MARKER = "[removed marker]";
    static final String TRUNCATED = " …[truncated]";

    private static final Pattern MARKER =
            Pattern.compile("<\\s*/?\\s*untrusted_email_data[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}\\p{Cf}&&[^\\n\\t]]");

    public static String clean(String text, int maxChars) {
        String cleaned = INVISIBLE.matcher(text).replaceAll("");
        cleaned = MARKER.matcher(cleaned).replaceAll(REMOVED_MARKER);
        if (cleaned.length() > maxChars) {
            cleaned = cleaned.substring(0, maxChars) + TRUNCATED;
        }
        return cleaned;
    }

    /** Wraps text that was already passed through {@link #clean}. */
    public static String envelope(String cleanedText) {
        return OPEN + "\n" + cleanedText + "\n" + CLOSE;
    }
}
