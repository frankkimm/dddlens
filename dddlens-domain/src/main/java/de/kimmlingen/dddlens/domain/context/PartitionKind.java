package de.kimmlingen.dddlens.domain.context;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What the parts of an application are. The kind holds for all parts of one application; only bounded contexts are
 * parts of the system model, areas and subdomains stay inside their application.
 */
public enum PartitionKind {

    /** Area of an application that is one bounded context as a whole. */
    AREA("area", "area-", "bereich-"),

    /** Subdomain: a part of the problem space, possibly with a classification of its own. */
    SUBDOMAIN("subdomain", "subdomain-", "subdomaene-"),

    /** Bounded context: a model of its own with its own language. */
    BOUNDED_CONTEXT("bounded-context", "context-", "kontext-");

    private final String fileName;

    private final String diagramPrefix;

    private final String legacyDiagramPrefix;

    PartitionKind(final String fileName, final String diagramPrefix, final String legacyDiagramPrefix) {
        this.fileName = fileName;
        this.diagramPrefix = diagramPrefix;
        this.legacyDiagramPrefix = legacyDiagramPrefix;
    }

    /**
     * Returns the name in configuration files and exports.
     *
     * @return the name, e.g. {@code bounded-context}
     */
    public String fileName() {
        return fileName;
    }

    /**
     * Returns the prefix of the identifiers of the diagrams per part.
     *
     * @param legacy {@code true} for the German naming scheme
     * @return the prefix, e.g. {@code area-} or {@code bereich-}
     */
    public String diagramPrefix(final boolean legacy) {
        return legacy ? legacyDiagramPrefix : diagramPrefix;
    }

    /**
     * Finds a kind by its name in configuration files.
     *
     * @param name the name; surrounding blanks do not matter
     * @return the kind, empty if unknown or {@code null}
     */
    public static Optional<PartitionKind> ofFileName(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(kind -> kind.fileName.equals(name.strip())).findFirst();
    }

    /**
     * Lists the names of all kinds.
     *
     * @return the names, separated by comma
     */
    public static String fileNames() {
        return Arrays.stream(values()).map(PartitionKind::fileName).collect(Collectors.joining(", "));
    }
}
