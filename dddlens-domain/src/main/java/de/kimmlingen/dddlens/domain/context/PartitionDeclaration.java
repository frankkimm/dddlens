package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Declaration of a part of an application, as written in the configuration.
 *
 * @param name           name, unique in the application
 * @param description    description or {@code null}
 * @param common         {@code true} for the common part (shared kernel)
 * @param abbreviation   abbreviation or {@code null} to derive it from the name
 * @param classification own classification or {@code null}
 * @param packages       package patterns, already relative to the base package resolved
 * @param aggregates     aggregate roots; everything in their frame and their use cases belong to the part
 * @param classes        single classes; they take precedence over aggregates, modules and packages
 * @param modules        Maven modules whose types belong to the part; they come after aggregates and before packages
 * @param location       position in the configuration file for messages, e.g. {@code line 3, column 5}
 */
public record PartitionDeclaration(String name, String description, boolean common, String abbreviation,
        Classification classification, List<PackagePattern> packages, List<TypeRef> aggregates,
        List<TypeRef> classes, List<String> modules, String location) {

    /**
     * Validates the components.
     *
     * @param name           not blank
     * @param description    description or {@code null}
     * @param common         common part
     * @param abbreviation   abbreviation or {@code null}
     * @param classification classification or {@code null}
     * @param packages       patterns; {@code null} becomes empty
     * @param aggregates     roots; {@code null} becomes empty
     * @param classes        classes; {@code null} becomes empty
     * @param modules        modules; {@code null} becomes empty
     * @param location       position; {@code null} becomes empty
     */
    public PartitionDeclaration {
        Objects.requireNonNull(name, "name");
        packages = packages == null ? List.of() : List.copyOf(packages);
        aggregates = aggregates == null ? List.of() : List.copyOf(aggregates);
        classes = classes == null ? List.of() : List.copyOf(classes);
        modules = modules == null ? List.of() : List.copyOf(modules);
        if (packages.isEmpty() && aggregates.isEmpty() && classes.isEmpty() && modules.isEmpty()) {
            throw new IllegalArgumentException("part " + name + " needs packages, aggregates, classes or modules");
        }
        location = location == null ? "" : location;
    }

    /**
     * Creates a declaration without modules.
     *
     * @param name           not blank
     * @param description    description or {@code null}
     * @param common         common part
     * @param abbreviation   abbreviation or {@code null}
     * @param classification classification or {@code null}
     * @param packages       patterns; {@code null} becomes empty
     * @param aggregates     roots; {@code null} becomes empty
     * @param classes        classes; {@code null} becomes empty
     * @param location       position; {@code null} becomes empty
     */
    public PartitionDeclaration(final String name, final String description, final boolean common,
            final String abbreviation, final Classification classification, final List<PackagePattern> packages,
            final List<TypeRef> aggregates, final List<TypeRef> classes, final String location) {
        this(name, description, common, abbreviation, classification, packages, aggregates, classes, null, location);
    }
}
