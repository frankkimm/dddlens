package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.List;
import java.util.Objects;

/**
 * What the POM of an analysed module says: its coordinate and its dependencies, and the aggregating POMs above it.
 *
 * @param groupId      group, taken from the parent if the POM names none
 * @param artifactId   artifact
 * @param dependencies dependencies outside the scopes {@code test} and {@code import}
 * @param aggregators  artifacts of the POMs of packaging {@code pom} above the module that name it under
 *                     {@code modules}, the nearest first; empty for a module read from an archive
 */
public record ModulePom(String groupId, String artifactId, List<Dependency> dependencies, List<String> aggregators) {

    /**
     * Validates the coordinate and copies the lists.
     *
     * @param groupId      group; required
     * @param artifactId   artifact; required
     * @param dependencies dependencies; {@code null} becomes empty
     * @param aggregators  aggregating POMs; {@code null} becomes empty
     */
    public ModulePom {
        Objects.requireNonNull(groupId, "groupId");
        Objects.requireNonNull(artifactId, "artifactId");
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        aggregators = aggregators == null ? List.of() : List.copyOf(aggregators);
    }

    /**
     * Creates the POM of a module without aggregating POMs above it.
     *
     * @param groupId      group; required
     * @param artifactId   artifact; required
     * @param dependencies dependencies; {@code null} becomes empty
     */
    public ModulePom(final String groupId, final String artifactId, final List<Dependency> dependencies) {
        this(groupId, artifactId, dependencies, null);
    }

    /**
     * Returns the same POM with the aggregating POMs above it.
     *
     * @param chain the artifacts, the nearest first
     * @return the POM
     */
    public ModulePom withAggregators(final List<String> chain) {
        return new ModulePom(groupId, artifactId, dependencies, chain);
    }

    /**
     * Returns the coordinate, e.g. {@code com.example:order-domain}.
     *
     * @return group and artifact
     */
    public String coordinate() {
        return groupId + ":" + artifactId;
    }

    /**
     * A dependency in the POM.
     *
     * @param groupId    group
     * @param artifactId artifact
     * @param scope      scope; {@code null} becomes {@code compile}
     */
    public record Dependency(String groupId, String artifactId, String scope) {

        /**
         * Validates the coordinate and applies the default scope.
         *
         * @param groupId    group; required
         * @param artifactId artifact; required
         * @param scope      scope; {@code null} becomes {@code compile}
         */
        public Dependency {
            Objects.requireNonNull(groupId, "groupId");
            Objects.requireNonNull(artifactId, "artifactId");
            scope = scope == null || scope.isBlank() ? "compile" : scope;
        }

        /**
         * Returns the coordinate.
         *
         * @return group and artifact
         */
        public String coordinate() {
            return groupId + ":" + artifactId;
        }
    }
}
