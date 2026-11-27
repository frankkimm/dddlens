package de.kimmlingen.dddlens.domain.model;

import java.util.Objects;

/**
 * Module of an application a type was read from: an archive or the class directory of a build module.
 *
 * @param name         name of the module, e.g. {@code order-adapter-in-web}
 * @param abbreviation abbreviation shown in front of class names, e.g. {@code aiw}
 */
public record ModuleRef(String name, String abbreviation) {

    /**
     * Validates the components.
     *
     * @param name         name; must not be blank
     * @param abbreviation abbreviation; must not be blank
     */
    public ModuleRef {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(abbreviation, "abbreviation");
        if (name.isBlank() || abbreviation.isBlank()) {
            throw new IllegalArgumentException("name and abbreviation of a module must not be blank");
        }
    }
}
