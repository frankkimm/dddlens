package de.kimmlingen.dddlens.domain.model;

import java.util.Objects;

/**
 * Declared part of an application a type belongs to, as shown in front of class names.
 *
 * @param name         name of the part
 * @param abbreviation abbreviation in the diagrams
 */
public record PartRef(String name, String abbreviation) {

    /**
     * Validates the components.
     *
     * @param name         not {@code null}
     * @param abbreviation not {@code null}
     */
    public PartRef {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(abbreviation, "abbreviation");
    }
}
