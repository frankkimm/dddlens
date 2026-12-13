package io.camunda.client.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Stand-in for the annotation of a deployment of the Spring SDK, for tests.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Deployment {

    /**
     * The deployed resources.
     *
     * @return patterns of resources
     */
    String[] resources();
}
