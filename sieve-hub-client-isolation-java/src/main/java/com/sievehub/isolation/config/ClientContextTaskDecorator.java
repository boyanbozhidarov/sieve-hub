package com.sievehub.isolation.config;

import org.springframework.core.task.TaskDecorator;

import com.sievehub.isolation.ClientContext;

/** Hands the client context and MDC of the submitting thread to Spring-managed executors. */
public class ClientContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return ClientContext.wrap(runnable);
    }
}
