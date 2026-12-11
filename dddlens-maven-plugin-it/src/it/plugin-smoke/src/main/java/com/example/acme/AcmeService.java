package com.example.acme;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Invented annotation of a company library: the class serves HTTP requests under a path.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface AcmeService {

    /**
     * Path of the service.
     *
     * @return the path
     */
    String value();
}
