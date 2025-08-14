package com.database.courses_registry.CustomMetrics;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TimedMetric {

    String value() default "";

    String[] tags() default {};

    boolean recordCounter() default true;

    String counterName() default "";
}
