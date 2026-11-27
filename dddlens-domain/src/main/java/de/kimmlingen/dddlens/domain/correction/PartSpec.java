package de.kimmlingen.dddlens.domain.correction;

import java.util.List;

/**
 * A part of an application as the user enters it.
 *
 * @param name        name of the part
 * @param packages    package patterns of its types, relative to the base package
 * @param description description; {@code null} for none
 * @param modules     Maven modules whose types belong to the part
 * @param common      {@code true} for a common part (shared kernel)
 */
public record PartSpec(String name, List<String> packages, String description, List<String> modules,
        boolean common) {

    /**
     * Copies the lists and drops empty texts.
     *
     * @param name        blank becomes {@code null}
     * @param packages    {@code null} becomes empty; blank patterns are dropped
     * @param description blank becomes {@code null}
     * @param modules     {@code null} becomes empty; blank names are dropped
     * @param common      common part
     */
    public PartSpec {
        name = name == null || name.isBlank() ? null : name.trim();
        packages = trimmed(packages);
        description = description == null || description.isBlank() ? null : description.trim();
        modules = trimmed(modules);
    }

    /**
     * Creates a part of packages.
     *
     * @param name        blank becomes {@code null}
     * @param packages    {@code null} becomes empty; blank patterns are dropped
     * @param description blank becomes {@code null}
     */
    public PartSpec(final String name, final List<String> packages, final String description) {
        this(name, packages, description, null, false);
    }

    private static List<String> trimmed(final List<String> values) {
        return values == null ? List.of() : values.stream().filter(value -> value != null && !value.isBlank())
            .map(String::trim).toList();
    }
}
