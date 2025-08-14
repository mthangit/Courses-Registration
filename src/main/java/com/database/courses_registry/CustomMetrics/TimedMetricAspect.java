package com.database.courses_registry.CustomMetrics;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * Aspect to handle @TimedMetric annotation and automatically apply metrics
 * to annotated methods.
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class TimedMetricAspect {

    private final MetricsRegistry metricsRegistry;

    @Around("@annotation(TimedMetric)")
    public Object measureExecutionTime(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        TimedMetric annotation = method.getAnnotation(TimedMetric.class);

        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = method.getName();

        String timerName = annotation.value().isEmpty() ?
            className + "." + methodName + ".timer" : annotation.value();
        String counterName = annotation.counterName().isEmpty() ?
            className + "." + methodName + ".count" : annotation.counterName();

        String[] tags = annotation.tags();
        String[] finalTags = new String[tags.length + 4];
        finalTags[0] = "class";
        finalTags[1] = className;
        finalTags[2] = "method";
        finalTags[3] = methodName;
        System.arraycopy(tags, 0, finalTags, 4, tags.length);

        if (annotation.recordCounter()) {
            metricsRegistry.incrementCounter(counterName, finalTags);
        }

        return metricsRegistry.timeExecution(timerName, () -> {
            try {
                return joinPoint.proceed();
            } catch (Throwable e) {
                if (e instanceof RuntimeException) {
                    throw (RuntimeException) e;
                }
                throw new RuntimeException(e);
            }
        }, finalTags);
    }
}
