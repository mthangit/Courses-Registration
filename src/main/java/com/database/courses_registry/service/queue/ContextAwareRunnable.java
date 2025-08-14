package com.database.courses_registry.service.queue;

import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;

public class ContextAwareRunnable implements Runnable {
    private final Runnable delegate;
    private final Context context;

    public ContextAwareRunnable(Runnable delegate) {
        this.delegate = delegate;
        this.context = Context.current();
    }

    @Override
    public void run() {
        try (Scope scope = context.makeCurrent()) {
            delegate.run();
        }
    }
}

