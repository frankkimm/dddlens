package de.kimmlingen.dddlens.domain.diagram;

/**
 * Kind of diagram.
 */
public enum DiagramKind {
    /** All domain types. */
    DOMAIN_OVERVIEW,
    /** One aggregate with everything flowing into it. */
    DOMAIN_AGGREGATE,
    /** A configured topic. */
    DOMAIN_TOPIC,

    /** Domain diagram of one declared part of the application. */
    DOMAIN_PARTITION,
    /** Domain picture of an application without aggregates: model frames in the centre, services and ports around. */
    DOMAIN_MODEL,
    /** One area of the domain picture with the use cases leading to it, for applications without aggregates. */
    DOMAIN_AREA,
    /**
     * Overview of a large application without aggregates: its areas as boxes with their dependencies, grouped by
     * part; it takes the place of the domain picture, which then becomes an additional file.
     */
    DOMAIN_AREAS,
    /** Overview of the primary adapters. */
    ADAPTER_IN_OVERVIEW,
    /** One primary adapter in detail. */
    ADAPTER_IN_DETAIL,
    /** Overview of the secondary adapters. */
    ADAPTER_OUT_OVERVIEW,
    /** One group of secondary adapters in detail. */
    ADAPTER_OUT_DETAIL,
    /** Sequence diagram of one application service. */
    SEQUENCE,
    /** Everything one use case touches, from its callers to tables, external systems and channels, by layer. */
    USE_CASE,
    /** The Maven modules of the application by layer, with their dependencies. */
    MODULES
}
