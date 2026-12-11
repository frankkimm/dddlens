package com.example.acme;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Invented annotation of a company library: the method answers requests under a path below that of its service.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AcmeRoute {

    /**
     * Path below the service.
     *
     * @return the path
     */
    String value() default "";

    /**
     * HTTP method.
     *
     * @return the method
     */
    String method() default "POST";
}
