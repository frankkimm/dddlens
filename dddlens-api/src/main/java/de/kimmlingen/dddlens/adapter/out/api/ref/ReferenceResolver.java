package de.kimmlingen.dddlens.adapter.out.api.ref;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.frontend.port.out.ApiDescriptionPort.References;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Follows {@code $ref} in descriptions of interfaces: within the document ({@code #/components/…}) and to further
 * documents relative to it, in a directory, a jar or at an address. References are followed only where a reader asks
 * for it; a reference that leads in a circle, to a document that cannot be read or to a part that does not exist
 * becomes a finding.
 */
public final class ReferenceResolver {

    private static final String REF = "$ref";

    private final ObjectMapper mapper;
    private final String source;
    private final References references;
    private final Target root;
    private final Map<String, JsonNode> documents = new HashMap<>();
    private final Set<Finding> findings = new LinkedHashSet<>();

    /**
     * Creates a resolver for one description.
     *
     * @param mapper     reads the texts of further documents
     * @param source     where the description comes from, for findings
     * @param root       the read description
     * @param references reads further documents; {@link References#NONE} to stay within the description
     */
    public ReferenceResolver(final ObjectMapper mapper, final String source, final JsonNode root,
            final References references) {
        this.mapper = mapper;
        this.source = source;
        this.references = references == null ? References.NONE : references;
        this.root = new Target(root, this.references.location(), root, null);
        if (this.root.location() != null) {
            documents.put(this.root.location(), root);
        }
    }

    /**
     * Returns the description itself.
     *
     * @return the root of the description
     */
    public Target root() {
        return root;
    }

    /**
     * Returns a part of a document read before, without following references.
     *
     * @param within  the document
     * @param node    a node of it
     * @return the node as part of the document
     */
    public Target in(final Target within, final JsonNode node) {
        return new Target(node, within.location(), within.document(), null);
    }

    /**
     * Follows the references of a node until a node without reference is reached.
     *
     * @param start a node; if it has no {@code $ref}, it is returned
     * @return the node referred to; empty if a reference cannot be followed, which is recorded as finding
     */
    public Optional<Target> follow(final Target start) {
        Target current = start;
        String last = start.reference();
        final Set<String> seen = new HashSet<>();
        while (current.node().isObject() && current.node().path(REF).isTextual()) {
            final String reference = current.node().get(REF).asText();
            final int hash = reference.indexOf('#');
            final String document = hash < 0 ? reference : reference.substring(0, hash);
            final String pointer = hash < 0 ? "" : decode(reference.substring(hash + 1));
            final String location;
            final JsonNode target;
            if (document.isEmpty()) {
                location = current.location();
                target = current.document();
            } else {
                location = Locations.resolve(current.location(), document);
                if (location == null) {
                    return unresolved(reference, "no location to resolve it against");
                }
                target = document(location);
                if (target == null) {
                    return unresolved(reference, "the document cannot be read");
                }
            }
            if (!seen.add(location + "#" + pointer)) {
                return unresolved(reference, "it leads in a circle");
            }
            final JsonNode node = pointer.isEmpty() ? target : target.at(pointer);
            if (node.isMissingNode()) {
                return unresolved(reference, "the document has no such part");
            }
            last = reference;
            current = new Target(node, location, target, last);
        }
        return Optional.of(current);
    }

    /**
     * Returns what following references found.
     *
     * @return the findings, each once, in order of occurrence
     */
    public List<Finding> findings() {
        return List.copyOf(findings);
    }

    private Optional<Target> unresolved(final String reference, final String reason) {
        findings.add(Finding.of(FindingCategory.REFERENCE_UNRESOLVED, null, source, reference, reason));
        return Optional.empty();
    }

    private JsonNode document(final String location) {
        if (documents.containsKey(location)) {
            return documents.get(location);
        }
        JsonNode read = null;
        final Optional<String> text = references.read(location);
        if (text.isPresent()) {
            try {
                read = mapper.readTree(text.get());
            } catch (final IOException e) {
                read = null;
            }
        }
        documents.put(location, read);
        return read;
    }

    private static String decode(final String pointer) {
        return pointer.indexOf('%') < 0 ? pointer
            : URLDecoder.decode(pointer.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    /**
     * A node in a document, with the document and its location, so that relative references in it can be followed.
     *
     * @param node      the node
     * @param location  absolute location of the document; {@code null} if unknown
     * @param document  the root of the document
     * @param reference the last reference followed to reach the node; {@code null} if none
     */
    public record Target(JsonNode node, String location, JsonNode document, String reference) {

        /**
         * Names the node by the reference that led to it: the last part of the pointer, otherwise the file name
         * without extension, e.g. {@code OrderPlaced} for {@code #/components/schemas/OrderPlaced} and for
         * {@code ../schemas/OrderPlaced.yaml}.
         *
         * @return the name; {@code null} if reached without reference
         */
        public String referenceName() {
            if (reference == null) {
                return null;
            }
            final int hash = reference.indexOf('#');
            final String pointer = hash < 0 ? "" : reference.substring(hash + 1);
            if (!pointer.isBlank() && !"/".equals(pointer)) {
                final String last = pointer.substring(pointer.lastIndexOf('/') + 1);
                return decode(last).replace("~1", "/").replace("~0", "~");
            }
            final String document = hash < 0 ? reference : reference.substring(0, hash);
            final String file = document.substring(document.lastIndexOf('/') + 1);
            final int dot = file.lastIndexOf('.');
            final String name = dot > 0 ? file.substring(0, dot) : file;
            return name.isBlank() ? null : name;
        }

        /**
         * Tells whether the node is an object with the given property.
         *
         * @param property the property
         * @return {@code true} if present
         */
        public boolean has(final String property) {
            return node.isObject() && node.has(property);
        }

        /**
         * Returns a text property of the node.
         *
         * @param property the property
         * @return the text; {@code null} if absent or blank
         */
        public String text(final String property) {
            final JsonNode value = node.path(property);
            return value.isValueNode() && !value.asText().isBlank() ? value.asText().strip() : null;
        }

        /**
         * Returns a text property in lower case.
         *
         * @param property the property
         * @return the text in lower case; {@code null} if absent
         */
        public String lowerText(final String property) {
            final String text = text(property);
            return text == null ? null : text.toLowerCase(Locale.ROOT);
        }
    }
}
