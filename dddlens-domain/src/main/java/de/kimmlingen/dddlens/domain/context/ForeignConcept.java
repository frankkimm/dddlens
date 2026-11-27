package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Types of an application that are concepts of another system, e.g. an identifier the other system issues.
 *
 * @param owner       name of the system the concepts belong to
 * @param types       the types, not empty
 * @param description description or {@code null}
 * @param location    position in the configuration file for messages
 */
public record ForeignConcept(String owner, SortedSet<TypeRef> types, String description, String location) {

    /**
     * Validates the components.
     *
     * @param owner       not blank
     * @param types       not empty
     * @param description description or {@code null}; blank becomes {@code null}
     * @param location    position; {@code null} becomes empty
     */
    public ForeignConcept {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("a foreign concept needs an owner");
        }
        owner = owner.strip();
        if (types == null || types.isEmpty()) {
            throw new IllegalArgumentException("foreign concepts of " + owner + " need at least one type");
        }
        types = Collections.unmodifiableSortedSet(new TreeSet<>(types));
        description = description == null || description.isBlank() ? null : description.strip();
        location = location == null ? "" : location;
    }
}
