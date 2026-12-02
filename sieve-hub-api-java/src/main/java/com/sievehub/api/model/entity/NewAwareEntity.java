package com.sievehub.api.model.entity;

import java.util.UUID;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/**
 * Base for entities whose id is assigned by the application. Lets Spring Data insert them with
 * {@code persist} instead of a {@code merge}, which would first look the id up.
 */
@MappedSuperclass
public abstract class NewAwareEntity implements Persistable<UUID> {

    @Transient
    private boolean isNew = true;

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        isNew = false;
    }
}
