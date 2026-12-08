package com.sievehub.classifier.support;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;

/**
 * Collects every log event of the root logger until closed, with {@code com.sievehub} switched to
 * DEBUG, so tests see everything the application could log.
 */
public final class LogCapture implements AutoCloseable {

    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final Logger application = (Logger) LoggerFactory.getLogger("com.sievehub");
    private final Level previousLevel = application.getLevel();
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private LogCapture() {
        application.setLevel(Level.DEBUG);
        appender.start();
        root.addAppender(appender);
    }

    public static LogCapture start() {
        return new LogCapture();
    }

    public List<ILoggingEvent> events() {
        return List.copyOf(appender.list);
    }

    public List<ILoggingEvent> events(Predicate<ILoggingEvent> filter) {
        return events().stream().filter(filter).toList();
    }

    /** Everything a structured log line could contain: message, MDC, key-value pairs and stack trace. */
    public String render() {
        return events().stream().map(LogCapture::render).collect(Collectors.joining("\n"));
    }

    public static boolean hasKeyValue(ILoggingEvent event, String key, Object value) {
        return event.getKeyValuePairs() != null && event.getKeyValuePairs().stream()
                .anyMatch(pair -> pair.key.equals(key) && String.valueOf(pair.value).equals(String.valueOf(value)));
    }

    private static String render(ILoggingEvent event) {
        Map<String, String> mdc = event.getMDCPropertyMap();
        String keyValues = event.getKeyValuePairs() == null ? "" : event.getKeyValuePairs().toString();
        String throwable = event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy());
        return event.getLevel() + " " + event.getLoggerName() + " " + event.getFormattedMessage()
                + " " + mdc + " " + keyValues + " " + throwable;
    }

    @Override
    public void close() {
        root.detachAppender(appender);
        appender.stop();
        application.setLevel(previousLevel);
    }
}
