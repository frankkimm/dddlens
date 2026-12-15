package de.kimmlingen.dddlens.adapter.out.api.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.adapter.out.api.ref.ReferenceResolver;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiPaths;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.spi.ApiDescriptionExtension;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads OpenAPI specifications (version 3, YAML or JSON): every path with its HTTP methods and their
 * {@code operationId}, the path prefixed with the path of the first server. A path kept in a file of its own is
 * followed by its {@code $ref}. Schemas are not read; operations are enough to match calls and endpoints.
 */
public final class OpenApiExtension implements ApiDescriptionExtension {

    /** Identifier of the extension. */
    public static final String ID = "api-openapi";

    private static final Set<String> VERBS = Set.of("get", "put", "post", "delete", "options", "head", "patch",
        "trace");

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.API_DESCRIPTION);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<ApiSpecification> read(final String name, final String source, final String text) {
        return read(name, source, text, References.NONE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<ApiSpecification> read(final String name, final String source, final String text,
            final References references) {
        final JsonNode root;
        try {
            // YAML is a superset of JSON, so one parser reads both
            root = mapper.readTree(text);
        } catch (final IOException e) {
            return Optional.empty();
        }
        if (root == null || !root.isObject() || !root.path("openapi").isTextual() || !root.path("paths").isObject()) {
            return Optional.empty();
        }
        final String title = root.path("info").path("title").asText("");
        final String specification = title.isBlank() ? name : title;
        final String base = basePath(root.path("servers"));
        final List<ApiOperation> operations = new ArrayList<>();
        final ReferenceResolver resolver = new ReferenceResolver(mapper, source, root, references);
        final Iterator<Map.Entry<String, JsonNode>> paths = root.path("paths").fields();
        while (paths.hasNext()) {
            final Map.Entry<String, JsonNode> path = paths.next();
            // a path item may be kept in a file of its own
            final Optional<ReferenceResolver.Target> item = resolver.follow(resolver.in(resolver.root(),
                path.getValue()));
            if (item.isEmpty()) {
                continue;
            }
            final Iterator<Map.Entry<String, JsonNode>> methods = item.get().node().fields();
            while (methods.hasNext()) {
                final Map.Entry<String, JsonNode> method = methods.next();
                final String verb = method.getKey().toLowerCase(Locale.ROOT);
                if (!VERBS.contains(verb) || !method.getValue().isObject()) {
                    continue;
                }
                final List<String> tags = new ArrayList<>();
                method.getValue().path("tags").forEach(tag -> {
                    if (tag.isTextual() && !tag.asText().isBlank()) {
                        tags.add(tag.asText());
                    }
                });
                operations.add(new ApiOperation(specification, method.getValue().path("operationId").asText(null),
                    verb, ApiPaths.normalise(base + "/" + path.getKey()), tags));
            }
        }
        return Optional.of(new ApiSpecification(specification, source, operations, null, null,
            resolver.findings(), base, root.path("info").path("version").asText("")));
    }

    /** The path of the first server, e.g. {@code /api} of {@code https://example.com/api}; empty without one. */
    private static String basePath(final JsonNode servers) {
        if (!servers.isArray() || servers.isEmpty()) {
            return "";
        }
        final String url = servers.get(0).path("url").asText("");
        if (url.isBlank() || url.contains("{")) {
            return "";
        }
        final String path = ApiPaths.normalise(url);
        return "/".equals(path) ? "" : path;
    }
}
