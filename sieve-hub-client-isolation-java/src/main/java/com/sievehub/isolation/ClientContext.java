package com.sievehub.isolation;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.sievehub.isolation.exception.MissingClientContextException;
import com.sievehub.isolation.model.ClientId;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The client the current thread works for.
 *
 * <p>The context can only be set for the duration of a call through {@link #runAs}, which always
 * restores the previous value, so a pooled or virtual thread never keeps another client's identity.
 * The client must come from an authenticated identity or a verified event, never from request data.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientContext {

    private static final ThreadLocal<@Nullable ClientId> CURRENT = new ThreadLocal<>();

    public static <T> T runAs(ClientId clientId, Supplier<T> action) {
        Objects.requireNonNull(clientId, "clientId");
        ClientId previous = CURRENT.get();
        CURRENT.set(clientId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static void runAs(ClientId clientId, Runnable action) {
        runAs(clientId, () -> {
            action.run();
            return null;
        });
    }

    /** @throws MissingClientContextException when no client is set */
    public static ClientId current() {
        ClientId clientId = CURRENT.get();
        if (clientId == null) {
            throw new MissingClientContextException();
        }
        return clientId;
    }

    public static Optional<ClientId> currentIfPresent() {
        return Optional.ofNullable(CURRENT.get());
    }
}
