package de.kimmlingen.dddlens.domain.model;

/**
 * Kind of a relation between two types.
 */
public enum RelationKind {
    /** Aggregate or entity contains an entity or value object. */
    CONTAINS,
    /** Entity is identified by an identity type. */
    IDENTIFIED_BY,
    /** Type references an aggregate by its identity. */
    REFERENCES_BY_ID,
    /** Repository manages an aggregate. */
    MANAGES,
    /** Command or query is processed by a service. */
    PROCESSES,
    /** Type uses another type (e.g. a service calls a port). */
    USES,
    /** Port provides methods to a caller. */
    PROVIDES,
    /** Port or read model reads data of an aggregate. */
    READS_FROM,
    /** Port writes data of an aggregate. */
    WRITES_TO,
    /** Read model is projected from an aggregate. */
    PROJECTED_FROM,
    /** Type implements an interface (e.g. an adapter implements a port or a generated API). */
    IMPLEMENTS,
    /** Mapper maps one type to another. */
    MAPPED_BY,
    /** Foreign key between two persistence entities. */
    FOREIGN_KEY,
    /** Method call, used for sequence diagrams. */
    CALLS
}
