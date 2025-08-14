package com.database.courses_registry.config;

import io.micrometer.context.ContextSnapshot;
import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.tracing.Tracer;
import org.springframework.core.task.TaskDecorator;

import java.util.Objects;

public class TracingTaskDecorator implements TaskDecorator {

    private final ContextSnapshotFactory contextSnapshotFactory;

    public TracingTaskDecorator(ContextSnapshotFactory contextSnapshotFactory, Tracer tracer) {
        this.contextSnapshotFactory = contextSnapshotFactory;
        this.tracer = tracer;
    }

    private final Tracer tracer;

    @Override
    public Runnable decorate(Runnable delegate) {
        ContextSnapshot snapshot = contextSnapshotFactory.captureAll();
        var parentSpan = tracer.currentSpan();

        return () -> {
            try (ContextSnapshot.Scope scope = snapshot.setThreadLocals()) {
                var span = Objects.requireNonNull(tracer.nextSpan(parentSpan)).name("async-child-span").start();
                try (Tracer.SpanInScope ws = tracer.withSpan(span)) {
                    delegate.run();
                } catch (Exception e) {
                    span.error(e);
                    throw e;
                } finally {
                    span.end();
                }
            }
        };
    }
}

