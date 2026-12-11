package de.kimmlingen.dddlens.spi;

/**
 * The kinds of extensions.
 */
public enum ExtensionKind {

    /** Reads the inputs of a project in one language, e.g. Java. */
    LANGUAGE,

    /** Recognises one technology of a language, e.g. Kafka in Java. */
    TECHNOLOGY,

    /** Contributes roles of types, e.g. from jMolecules annotations. */
    ROLE_SOURCE,

    /** Reads a description of interfaces, e.g. an OpenAPI specification. */
    API_DESCRIPTION,

    /** Writes and reads exports in one format, e.g. JSON. */
    EXPORT,

    /** Sets documentation pages in one format, e.g. Markdown. */
    PAGE_FORMAT
}
