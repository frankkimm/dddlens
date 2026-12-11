package de.kimmlingen.dddlens.domain.workspace;

import java.util.Locale;
import java.util.Objects;

/**
 * A class of a frontend or of a package it uses that wraps HTTP requests, so that calls of it count as calls of
 * interfaces.
 *
 * @param className   name of the class
 * @param method      name of the method
 * @param verb        the HTTP method the method sends
 * @param urlArgument index of the argument that holds the address
 */
public record HttpWrapper(String className, String method, String verb, int urlArgument) {

    /**
     * Validates the wrapper.
     *
     * @param className   not blank
     * @param method      not blank
     * @param verb        not blank; upper case
     * @param urlArgument not negative
     */
    public HttpWrapper {
        Objects.requireNonNull(className, "className");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(verb, "verb");
        if (urlArgument < 0) {
            throw new IllegalArgumentException("urlArgument must not be negative");
        }
        verb = verb.toUpperCase(Locale.ROOT);
    }
}
