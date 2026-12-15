package de.kimmlingen.dddlens.adapter.out.api.backstage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.catalog.CatalogExtension;
import de.kimmlingen.dddlens.spi.catalog.CatalogFact;
import de.kimmlingen.dddlens.spi.catalog.CatalogFile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the software catalogue of Backstage: the entries {@code Component}, {@code System}, {@code Domain},
 * {@code API} and {@code Location} of a file such as {@code catalog-info.yaml}, with owner, product system, business
 * area, type, lifecycle, links, the interfaces provided and consumed and the annotations that find the entry in the
 * deliveries: the image ({@code jfrog-artifactory/image-name}), the labels of the resources
 * ({@code backstage.io/kubernetes-label-selector}) and the Argo CD application ({@code argocd/app-selector},
 * {@code argocd/instance-name}). Other kinds and documents of other tools are skipped; a document that is no valid YAML
 * is skipped as well.
 */
public final class BackstageExtension implements CatalogExtension {

    /** Identifier of the extension. */
    public static final String ID = "backstage";

    private static final String API_VERSION = "backstage.io/";

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.CATALOG);
    }

    /** {@inheritDoc}. */
    @Override
    public List<CatalogFact> entries(final CatalogFile file) {
        final List<CatalogFact> result = new ArrayList<>();
        final String[] lines = file.text().split("\\R", -1);
        int start = 0;
        for (int i = 0; i <= lines.length; i++) {
            if (i == lines.length || lines[i].matches("^---\\s*(#.*)?$")) {
                document(lines, start, i).ifPresent(result::add);
                start = i + 1;
            }
        }
        return result;
    }

    private Optional<CatalogFact> document(final String[] lines, final int from, final int to) {
        final String text = String.join("\n", Arrays.asList(lines).subList(from, to));
        if (text.isBlank()) {
            return Optional.empty();
        }
        final JsonNode node;
        try {
            node = mapper.readTree(text);
        } catch (final IOException e) {
            return Optional.empty();
        }
        if (node == null || !node.isObject() || !node.path("apiVersion").asText().startsWith(API_VERSION)) {
            return Optional.empty();
        }
        final CatalogEntry.Kind kind = switch (node.path("kind").asText()) {
            case "Component" -> CatalogEntry.Kind.COMPONENT;
            case "System" -> CatalogEntry.Kind.PRODUCT_SYSTEM;
            case "Domain" -> CatalogEntry.Kind.BUSINESS_AREA;
            case "API" -> CatalogEntry.Kind.API;
            case "Location" -> CatalogEntry.Kind.LOCATION;
            default -> null;
        };
        final String name = node.path("metadata").path("name").asText("");
        if (kind == null || name.isBlank()) {
            return Optional.empty();
        }
        final JsonNode metadata = node.path("metadata");
        final JsonNode spec = node.path("spec");
        final JsonNode annotations = metadata.path("annotations");
        final Map<String, String> links = new LinkedHashMap<>();
        for (final JsonNode link : metadata.path("links")) {
            final String url = link.path("url").asText("");
            if (!url.isBlank()) {
                links.put(link.path("title").asText(url), url);
            }
        }
        final List<String> targets = new ArrayList<>(texts(spec.path("targets")));
        if (spec.path("target").isTextual()) {
            targets.addFirst(spec.path("target").asText());
        }
        final CatalogEntry.Assignment assignment = new CatalogEntry.Assignment(
            Arrays.stream(annotations.path("jfrog-artifactory/image-name").asText("").split(","))
                .map(String::strip).filter(image -> !image.isEmpty()).toList(),
            text(annotations, "backstage.io/kubernetes-label-selector"), text(annotations, "argocd/app-selector"),
            text(annotations, "argocd/instance-name"));
        return Optional.of(new CatalogFact(kind, name, text(metadata, "title"), text(metadata,
            "description"), reference(text(spec, "owner")), reference(text(spec, "system")), reference(text(spec,
                "domain")), text(spec, "type"), text(spec, "lifecycle"), links, assignment, texts(spec.path(
                    "providesApis")).stream().map(BackstageExtension::reference).toList(), texts(spec.path(
                        "consumesApis")).stream().map(BackstageExtension::reference).toList(), targets,
            firstLine(lines, from, to), kind == CatalogEntry.Kind.API ? definition(spec.path("definition")) : null));
    }

    /**
     * The definition of an interface entry: a substitution {@code $openapi}, {@code $text} or {@code $yaml} with the
     * location of the specification, or the specification itself as text or as nested document; {@code null} for an
     * empty or missing one.
     */
    private CatalogEntry.Definition definition(final JsonNode definition) {
        if (definition.isTextual()) {
            return definition.asText().isBlank() ? null : new CatalogEntry.Definition(true, definition.asText());
        }
        if (!definition.isObject() || definition.isEmpty()) {
            return null;
        }
        for (final String substitution : List.of("$openapi", "$text", "$yaml")) {
            final String location = definition.path(substitution).asText("");
            if (definition.size() == 1 && !location.isBlank()) {
                return new CatalogEntry.Definition(false, location.strip());
            }
        }
        try {
            return new CatalogEntry.Definition(true, mapper.writeValueAsString(definition));
        } catch (final IOException e) {
            return null;
        }
    }

    /** The line of the first content of a document, from 1. */
    private static int firstLine(final String[] lines, final int from, final int to) {
        for (int i = from; i < to; i++) {
            final String line = lines[i].strip();
            if (!line.isEmpty() && !line.startsWith("#")) {
                return i + 1;
            }
        }
        return from + 1;
    }

    /** The name of a reference to an entity, e.g. {@code orders-api} of {@code api:default/orders-api}. */
    private static String reference(final String text) {
        if (text == null) {
            return null;
        }
        final String name = text.substring(text.indexOf(':') + 1);
        return name.substring(name.lastIndexOf('/') + 1);
    }

    private static String text(final JsonNode node, final String field) {
        final JsonNode value = node.path(field);
        return value.isValueNode() && !value.asText().isBlank() ? value.asText().strip() : null;
    }

    private static List<String> texts(final JsonNode node) {
        final List<String> result = new ArrayList<>();
        node.forEach(item -> {
            if (item.isValueNode() && !item.asText().isBlank()) {
                result.add(item.asText().strip());
            }
        });
        return result;
    }
}
