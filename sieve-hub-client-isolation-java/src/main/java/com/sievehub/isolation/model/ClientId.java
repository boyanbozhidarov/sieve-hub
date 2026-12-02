package com.sievehub.isolation.model;

import java.util.Objects;
import java.util.UUID;

/** Id of a client (one user account). Every piece of client data carries it. */
public record ClientId(UUID value) {

    public ClientId {
        Objects.requireNonNull(value, "value");
    }

    public static ClientId of(String value) {
        return new ClientId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
