package io.camunda.client.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Stand-in for the annotation of a job worker of the Spring SDK, for tests.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface JobWorker {

    /**
     * The job type.
     *
     * @return the type; empty for the name of the method
     */
    String type() default "";
}
