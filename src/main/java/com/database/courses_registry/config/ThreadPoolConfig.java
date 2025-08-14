package com.database.courses_registry.config;

import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.aop.ObservedAspect;
import io.micrometer.tracing.Tracer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
@Configuration
public class ThreadPoolConfig {

    @Bean("taskExecutor")
    public ThreadPoolTaskExecutor taskExecutor(
            ContextSnapshotFactory contextSnapshotFactory,
            Tracer tracer
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        
        executor.setCorePoolSize(300);
        executor.setMaxPoolSize(500);
        executor.setQueueCapacity(10000);
        executor.setKeepAliveSeconds(120);
        executor.setThreadNamePrefix("CourseRegistry-");
        executor.setTaskDecorator(new TracingTaskDecorator(contextSnapshotFactory, tracer));
        executor.setAllowCoreThreadTimeOut(false);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }
    
    @Bean("asyncDbExecutor") 
    public ThreadPoolTaskExecutor asyncDbExecutor(
            ContextSnapshotFactory contextSnapshotFactory,
            Tracer tracer
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(50);
        executor.setMaxPoolSize(200);
        executor.setQueueCapacity(10000);
        executor.setKeepAliveSeconds(300);
        executor.setThreadNamePrefix("AsyncDB-");
        executor.setTaskDecorator(new TracingTaskDecorator(contextSnapshotFactory, tracer));
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
    

    @Bean
    public ObservedAspect observedAspect(ObservationRegistry observationRegistry) {
        return new ObservedAspect(observationRegistry);
    }

    @Bean
    public ContextSnapshotFactory contextSnapshotFactory() {
        return ContextSnapshotFactory.builder().build();
    }

}
