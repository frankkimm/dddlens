package de.kimmlingen.dddlens.application.parts.model;

import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.util.List;
import java.util.Objects;

/**
 * Configured division of an application: what its parts are, the parts, kinds of relationships between them, concepts
 * of other systems and whether a diagram per part is rendered. Type names and package patterns are relative to the
 * base package.
 *
 * @param kind         what the parts are
 * @param entries      the parts in the order of the file
 * @param relations    declared kinds of relationships between parts
 * @param concepts     concepts of other systems
 * @param perPartition {@code true} to render a domain diagram per part
 */
public record PartitionsConfig(PartitionKind kind, List<PartitionConfig> entries, List<RelationConfig> relations,
        List<ForeignConceptConfig> concepts, boolean perPartition) {

    /** Configuration without declared parts. */
    public static final PartitionsConfig NONE = new PartitionsConfig(null, null, null, null, true);

    /**
     * Normalises the components.
     *
     * @param kind         kind; {@code null} becomes {@link PartitionKind#AREA}
     * @param entries      parts; {@code null} becomes empty
     * @param relations    relationships; {@code null} becomes empty
     * @param concepts     concepts; {@code null} becomes empty
     * @param perPartition diagram per part
     */
    public PartitionsConfig {
        kind = kind == null ? PartitionKind.AREA : kind;
        entries = entries == null ? List.of() : List.copyOf(entries);
        relations = relations == null ? List.of() : List.copyOf(relations);
        concepts = concepts == null ? List.of() : List.copyOf(concepts);
    }

    /**
     * Declared part.
     *
     * @param name           name
     * @param description    description or {@code null}
     * @param common         {@code true} for the common part
     * @param abbreviation   abbreviation or {@code null}
     * @param classification classification or {@code null}
     * @param packages       package patterns
     * @param aggregates     aggregate roots
     * @param classes        classes
     * @param modules        Maven modules whose types belong to the part
     * @param location       position in the file
     */
    public record PartitionConfig(String name, String description, boolean common, String abbreviation,
            Classification classification, List<String> packages, List<String> aggregates, List<String> classes,
            List<String> modules, String location) {

        /**
         * Validates and copies the components.
         *
         * @param name           not {@code null}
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
        public PartitionConfig {
            Objects.requireNonNull(name, "name");
            packages = packages == null ? List.of() : List.copyOf(packages);
            aggregates = aggregates == null ? List.of() : List.copyOf(aggregates);
            classes = classes == null ? List.of() : List.copyOf(classes);
            modules = modules == null ? List.of() : List.copyOf(modules);
            location = location == null ? "" : location;
        }

        /**
         * Creates a part without modules.
         *
         * @param name           not {@code null}
         * @param description    description or {@code null}
         * @param common         common part
         * @param abbreviation   abbreviation or {@code null}
         * @param classification classification or {@code null}
         * @param packages       patterns; {@code null} becomes empty
         * @param aggregates     roots; {@code null} becomes empty
         * @param classes        classes; {@code null} becomes empty
         * @param location       position; {@code null} becomes empty
         */
        public PartitionConfig(final String name, final String description, final boolean common,
                final String abbreviation, final Classification classification, final List<String> packages,
                final List<String> aggregates, final List<String> classes, final String location) {
            this(name, description, common, abbreviation, classification, packages, aggregates, classes, null,
                location);
        }
    }

    /**
     * Declared kind of a relationship between parts.
     *
     * @param from     downstream part
     * @param to       upstream part
     * @param kind     kind
     * @param location position in the file
     */
    public record RelationConfig(String from, String to, RelationKind kind, String location) {
    }

    /**
     * Concepts of another system.
     *
     * @param owner       the system
     * @param types       types of the application that are its concepts
     * @param description description or {@code null}
     * @param location    position in the file
     */
    public record ForeignConceptConfig(String owner, List<String> types, String description, String location) {

        /**
         * Copies the types.
         *
         * @param owner       owner
         * @param types       types; {@code null} becomes empty
         * @param description description
         * @param location    position
         */
        public ForeignConceptConfig {
            types = types == null ? List.of() : List.copyOf(types);
        }
    }
}
