package com.sievehub.classifier.model.enums;

public enum CategoryEnum {
    CORRESPONDENCE,
    FINANCE,
    INSTITUTIONS_AND_CONTRACTS,
    SECURITY_AND_ACCOUNTS,
    ORDERS_AND_DELIVERIES,
    SYSTEM_ALERTS,
    NOT_IMPORTANT;

    public boolean isImportant() {
        return this != NOT_IMPORTANT;
    }
}
