package com.sievehub.isolation;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

import com.sievehub.isolation.exception.MissingClientContextException;
import com.sievehub.isolation.logging.MdcKeys;
import com.sievehub.isolation.model.ClientId;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The client the current thread works for.
 *
 * <p>The context can only be set for the duration of a call through {@link #runAs}, which always
 * restores the previous value, so a pooled or virtual thread never keeps another client's identity.
 * The client must come from an authenticated identity or a verified event, never from request data.
 * {@link #runAs} also keeps the MDC key {@link MdcKeys#CLIENT_ID} in step, so every log line written
 * for a client carries its id.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientContext {

    private static final ThreadLocal<@Nullable ClientId> CURRENT = new ThreadLocal<>();

    public static <T> T runAs(ClientId clientId, Supplier<T> action) {
        Objects.requireNonNull(clientId, "clientId");
        ClientId previous = CURRENT.get();
        String previousMdc = MDC.get(MdcKeys.CLIENT_ID);
        CURRENT.set(clientId);
        MDC.put(MdcKeys.CLIENT_ID, clientId.toString());
        try {
            return action.get();
        } finally {
            setCurrent(previous);
            if (previousMdc == null) {
                MDC.remove(MdcKeys.CLIENT_ID);
            } else {
                MDC.put(MdcKeys.CLIENT_ID, previousMdc);
            }
        }
    }

    public static void runAs(ClientId clientId, Runnable action) {
        runAs(clientId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Hands the caller's client and MDC over to another thread: the returned task runs {@code task}
     * with both, then restores whatever that thread had before. The context is captured now, not
     * when the task runs.
     */
    public static Runnable wrap(Runnable task) {
        ClientId clientId = CURRENT.get();
        Map<String, String> mdc = MDC.getCopyOfContextMap();
        return () -> {
            ClientId previous = CURRENT.get();
            Map<String, String> previousMdc = MDC.getCopyOfContextMap();
            setCurrent(clientId);
            setMdc(mdc);
            try {
                task.run();
            } finally {
                setCurrent(previous);
                setMdc(previousMdc);
            }
        };
    }

    /** @throws MissingClientContextException when no client is set */
    public static ClientId current() {
        ClientId clientId = CURRENT.get();
        if (clientId == null) {
            log.warn("Client data was accessed without a client context");
            throw new MissingClientContextException();
        }
        return clientId;
    }

    public static Optional<ClientId> currentIfPresent() {
        return Optional.ofNullable(CURRENT.get());
    }

    private static void setCurrent(@Nullable ClientId clientId) {
        if (clientId == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(clientId);
        }
    }

    private static void setMdc(@Nullable Map<String, String> mdc) {
        if (mdc == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(mdc);
        }
    }
}
