package com.sievehub.isolation.support;

import java.util.List;
import java.util.function.Predicate;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/** Collects every log event of the root logger until closed. */
public final class LogCapture implements AutoCloseable {

    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private LogCapture() {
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

    public static boolean hasKeyValue(ILoggingEvent event, String key, Object value) {
        return event.getKeyValuePairs() != null && event.getKeyValuePairs().stream()
                .anyMatch(pair -> pair.key.equals(key) && String.valueOf(pair.value).equals(String.valueOf(value)));
    }

    @Override
    public void close() {
        root.detachAppender(appender);
        appender.stop();
    }
}
