package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A rendered resource of a delivery.
 *
 * @param kind        kind as written in the manifest, e.g. {@code Deployment}
 * @param apiGroup    group of its interface; empty for the core group
 * @param name        name
 * @param namespace   namespace
 * @param labels      labels
 * @param references  the resources it refers to, as kind and name, e.g. {@code ConfigMap/order}
 * @param template    path of the template in the chart it comes from; {@code null} if unknown
 * @param concept     what it means; {@code null} if it is understood only as a resource
 * @param application the application of the workspace it belongs to; {@code null} if none
 * @param line        line of the template where its document starts, from 1; 0 if unknown
 * @param manifest    the rendered document as YAML, data of secrets replaced by a mask; empty if unknown
 */
public record Resource(String kind, String apiGroup, String name, String namespace, Map<String, String> labels,
        List<String> references, String template, ResourceConcept concept, String application, int line,
        String manifest)
        implements Comparable<Resource> {

    /**
     * Validates and copies.
     *
     * @param kind        not blank
     * @param apiGroup    {@code null} becomes empty
     * @param name        {@code null} becomes empty
     * @param namespace   {@code null} becomes empty
     * @param labels      {@code null} becomes empty
     * @param references  {@code null} becomes empty
     * @param template    template or {@code null}
     * @param concept     concept or {@code null}
     * @param application application or {@code null}
     * @param line        negative becomes 0
     * @param manifest    {@code null} becomes empty
     */
    public Resource {
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("a resource needs a kind");
        }
        apiGroup = apiGroup == null ? "" : apiGroup;
        name = name == null ? "" : name;
        namespace = namespace == null ? "" : namespace;
        labels = labels == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(labels));
        references = references == null ? List.of() : references.stream().distinct().sorted().toList();
        line = Math.max(0, line);
        manifest = manifest == null ? "" : manifest;
    }

    /**
     * Creates a resource whose line in the template is not known.
     *
     * @param kind        kind
     * @param apiGroup    group of its interface
     * @param name        name
     * @param namespace   namespace
     * @param labels      labels
     * @param references  the resources it refers to
     * @param template    template or {@code null}
     * @param concept     concept or {@code null}
     * @param application application or {@code null}
     */
    public Resource(final String kind, final String apiGroup, final String name, final String namespace,
            final Map<String, String> labels, final List<String> references, final String template,
            final ResourceConcept concept, final String application) {
        this(kind, apiGroup, name, namespace, labels, references, template, concept, application, 0, "");
    }

    /**
     * Returns the resource with the line of the template where its document starts.
     *
     * @param start line from 1
     * @return the resource
     */
    public Resource at(final int start) {
        return new Resource(kind, apiGroup, name, namespace, labels, references, template, concept, application,
            start, manifest);
    }

    /**
     * Returns the resource assigned to an application.
     *
     * @param owner the application; {@code null} for none
     * @return the resource
     */
    public Resource assignedTo(final String owner) {
        return new Resource(kind, apiGroup, name, namespace, labels, references, template, concept, owner,
            line, manifest);
    }

    /**
     * Returns the resource with another concept.
     *
     * @param meaning the concept
     * @return the resource
     */
    public Resource withConcept(final ResourceConcept meaning) {
        return new Resource(kind, apiGroup, name, namespace, labels, references, template, meaning,
            application, line, manifest);
    }

    /**
     * The group the resource is shown in; resources understood only as resources are shown with the others.
     *
     * @return the group
     */
    public ResourceGroup group() {
        return concept == null ? ResourceGroup.OTHER : concept.group();
    }

    /**
     * Key of the resource in its delivery, e.g. {@code Deployment/order}.
     *
     * @return the key
     */
    public String key() {
        return kind + "/" + name;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final Resource other) {
        Objects.requireNonNull(other, "other");
        final int byGroup = group().compareTo(other.group());
        if (byGroup != 0) {
            return byGroup;
        }
        final int byConcept = Integer.compare(ConceptOrder.of(concept), ConceptOrder.of(other.concept));
        if (byConcept != 0) {
            return byConcept;
        }
        final int byKind = kind.compareTo(other.kind);
        return byKind != 0 ? byKind : name.compareTo(other.name);
    }
}
