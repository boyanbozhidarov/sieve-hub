package com.sievehub.isolation.support;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** Reads the transaction's {@code app.client_id} setting. */
@Service
@RequiredArgsConstructor
public class ClientSettingReader {

    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public String currentSetting() {
        return read();
    }

    @Transactional
    public String currentSettingInWriteTransaction() {
        return read();
    }

    private String read() {
        return (String) entityManager.createNativeQuery("select current_setting('app.client_id', true)")
                .getSingleResult();
    }
}
