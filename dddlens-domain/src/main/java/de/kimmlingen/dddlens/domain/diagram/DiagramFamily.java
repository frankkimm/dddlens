package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.List;

/**
 * Group of diagram kinds for which display options can be set together.
 */
public enum DiagramFamily {
    /** Domain diagrams: overview, aggregates, topics and the domain picture. */
    DOMAIN,
    /** Diagrams of the primary and secondary adapters. */
    ADAPTERS,
    /** Sequence diagrams. */
    SEQUENCES,
    /** Views of the use cases. */
    USE_CASES,
    /** The module diagram. */
    MODULES;

    /**
     * Returns the family of a kind of diagram.
     *
     * @param kind the kind
     * @return the family
     */
    public static DiagramFamily of(final DiagramKind kind) {
        return switch (kind) {
            case DOMAIN_OVERVIEW, DOMAIN_AGGREGATE, DOMAIN_TOPIC, DOMAIN_PARTITION, DOMAIN_MODEL, DOMAIN_AREA,
                DOMAIN_AREAS -> DOMAIN;
            case ADAPTER_IN_OVERVIEW, ADAPTER_IN_DETAIL, ADAPTER_OUT_OVERVIEW, ADAPTER_OUT_DETAIL -> ADAPTERS;
            case SEQUENCE -> SEQUENCES;
            case USE_CASE -> USE_CASES;
            case MODULES -> MODULES;
        };
    }

    /**
     * Returns the name in the configuration.
     *
     * @return the name, e.g. {@code adapters}; {@code useCases} for the views of the use cases
     */
    public String fileName() {
        return this == USE_CASES ? "useCases" : Choices.fileName(this);
    }

    /**
     * Returns the names of all families in the configuration.
     *
     * @return the names
     */
    public static List<String> fileNames() {
        return Arrays.stream(values()).map(DiagramFamily::fileName).toList();
    }

    /**
     * Finds the family of a name in the configuration.
     *
     * @param value the name, case is ignored
     * @return the family
     * @throws IllegalArgumentException for an unknown name
     */
    public static DiagramFamily ofFileName(final String value) {
        for (final DiagramFamily family : values()) {
            if (value != null && family.fileName().equalsIgnoreCase(value.trim())) {
                return family;
            }
        }
        throw new IllegalArgumentException(Choices.unknown(value, fileNames()));
    }
}
