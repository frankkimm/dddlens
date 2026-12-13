package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Objects;

/**
 * A definition of a delivery as a tool of continuous delivery describes it: what is delivered from which sources into
 * which namespace. A definition may stand for itself, be generated from a template with a list of elements, or name a
 * folder of further definitions.
 *
 * @param name        name of the definition, unique per source
 * @param kind        single, generated or aggregate
 * @param sources     the sources in their order: a chart, the files of values, a folder of further definitions
 * @param namespace   target namespace; {@code null} if not given
 * @param cluster     target cluster; {@code null} if not given
 * @param releaseName name the resources are rendered with; {@code null} or blank becomes the name
 * @param origin      where the definition is written
 * @param parent      name of the definition that defines this one; {@code null} for none
 */
public record DeliveryDefinition(String name, Kind kind, List<Source> sources, String namespace, String cluster,
        String releaseName, Origin origin, String parent) {

    /**
     * Validates and copies.
     *
     * @param name        not blank
     * @param kind        not {@code null}
     * @param sources     {@code null} becomes empty
     * @param namespace   namespace or {@code null}
     * @param cluster     cluster or {@code null}
     * @param releaseName release name; {@code null} or blank becomes the name
     * @param origin      not {@code null}
     * @param parent      parent or {@code null}
     */
    public DeliveryDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a definition needs a name");
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(origin, "origin");
        sources = sources == null ? List.of() : List.copyOf(sources);
        releaseName = releaseName == null || releaseName.isBlank() ? name : releaseName;
    }

    /**
     * Returns this definition as defined by another one.
     *
     * @param definingParent name of the defining definition
     * @return the definition with the parent
     */
    public DeliveryDefinition withParent(final String definingParent) {
        return new DeliveryDefinition(name, kind, sources, namespace, cluster, releaseName, origin, definingParent);
    }

    /**
     * The source that is a chart, i.e. that has a path and is no folder of further definitions.
     *
     * @return the chart sources in their order
     */
    public List<Source> charts() {
        return sources.stream().filter(source -> source.path() != null && !source.recurse()
            && kind != Kind.AGGREGATE).toList();
    }

    /** How a definition comes about. */
    public enum Kind {

        /** It stands for itself. */
        SINGLE,

        /** It is generated from a template, once per element of a list. */
        GENERATED,

        /** It names a folder with further definitions. */
        AGGREGATE
    }

    /**
     * A source of a definition.
     *
     * @param repository address of the repository as written in the definition
     * @param ref        branch, tag or commit; {@code null} becomes {@code HEAD}
     * @param path       path inside the repository; {@code null} for a source that only provides values
     * @param values     files of values in the order they are applied
     * @param recurse    whether the path is a folder of further definitions read with all its subfolders
     * @param reference  name under which other sources refer to this one; {@code null} for none
     */
    public record Source(String repository, String ref, String path, List<ValuesReference> values, boolean recurse,
            String reference) {

        /**
         * Validates and copies.
         *
         * @param repository not blank
         * @param ref        ref or {@code null}
         * @param path       path or {@code null}
         * @param values     {@code null} becomes empty
         * @param recurse    folder with subfolders
         * @param reference  reference or {@code null}
         */
        public Source {
            if (repository == null || repository.isBlank()) {
                throw new IllegalArgumentException("a source needs a repository");
            }
            ref = ref == null || ref.isBlank() ? "HEAD" : ref;
            path = path == null || path.isBlank() ? null : trimmed(path);
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /**
     * A file of values, resolved to its repository.
     *
     * @param repository address of the repository as written in the definition
     * @param ref        branch, tag or commit
     * @param path       path inside the repository
     */
    public record ValuesReference(String repository, String ref, String path) {

        /**
         * Validates.
         *
         * @param repository not blank
         * @param ref        ref or {@code null}, which becomes {@code HEAD}
         * @param path       not blank
         */
        public ValuesReference {
            if (repository == null || repository.isBlank() || path == null || path.isBlank()) {
                throw new IllegalArgumentException("a file of values needs a repository and a path");
            }
            ref = ref == null || ref.isBlank() ? "HEAD" : ref;
            path = trimmed(path);
        }
    }

    /**
     * Where something is written.
     *
     * @param repository address of the repository
     * @param ref        branch, tag or commit
     * @param file       path of the file inside the repository
     * @param line       line, 1-based; 0 if unknown
     */
    public record Origin(String repository, String ref, String file, int line) {

        /**
         * Validates.
         *
         * @param repository repository; {@code null} becomes empty
         * @param ref        ref; {@code null} becomes empty
         * @param file       file; {@code null} becomes empty
         * @param line       line, not negative
         */
        public Origin {
            repository = repository == null ? "" : repository;
            ref = ref == null ? "" : ref;
            file = file == null ? "" : file;
            if (line < 0) {
                throw new IllegalArgumentException("line must not be negative");
            }
        }

        /**
         * The file with its line, e.g. {@code apps/order.yaml:3}.
         *
         * @return the text
         */
        public String place() {
            return line > 0 ? file + ":" + line : file;
        }
    }

    private static String trimmed(final String path) {
        String result = path.replace('\\', '/').trim();
        while (result.startsWith("./")) {
            result = result.substring(2);
        }
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        while (result.endsWith("/") && result.length() > 1) {
            result = result.substring(0, result.length() - 1);
        }
        return result.isEmpty() ? "." : result;
    }
}
