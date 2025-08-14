package com.database.courses_registry.CustomMetrics;
import io.micrometer.core.instrument.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class MetricsRegistry {

    private final MeterRegistry meterRegistry;

    public MetricsRegistry(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void incrementCounter(String name, String... tags) {
        Counter counter = Counter.builder(name)
                .tags(tags)
                .register(meterRegistry);
        counter.increment();
    }

    public <T> T timeExecution(String name, java.util.function.Supplier<T> task, String... tags) {
        Timer timer = Timer.builder(name)
                .tags(tags)
                .register(meterRegistry);

        long startTime = System.nanoTime();
        try {
            T result = task.get();
            timer.record(System.nanoTime() - startTime, java.util.concurrent.TimeUnit.NANOSECONDS);
            return result;
        } catch (Exception e) {
            timer.record(System.nanoTime() - startTime, java.util.concurrent.TimeUnit.NANOSECONDS);
            throw new RuntimeException(e);
        }
    }
}
