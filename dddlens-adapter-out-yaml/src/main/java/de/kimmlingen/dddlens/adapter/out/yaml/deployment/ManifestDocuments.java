package de.kimmlingen.dddlens.adapter.out.yaml.deployment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits rendered manifests into their documents, each as a tree of maps, lists and scalar values, with the template
 * of the chart it comes from as the rendering tool notes it in a comment {@code # Source: <chart>/<template>}.
 */
public final class ManifestDocuments {

    private static final Pattern SOURCE = Pattern.compile("^#\\s*Source:\\s*(\\S+)\\s*$");

    private static final Pattern SEPARATOR = Pattern.compile("^---\\s*(#.*)?$");

    /** What stands in place of a value of a secret. */
    public static final String MASK = "••••••";

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());

    private final ObjectMapper writer = new ObjectMapper(YAMLFactory.builder()
        .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER).enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
        .build());

    /**
     * Reads the documents of a text.
     *
     * @param text the manifests
     * @return the documents with content; empty documents and documents that are no map are left out
     */
    public List<Document> read(final String text) {
        final List<Document> result = new ArrayList<>();
        final StringBuilder current = new StringBuilder();
        String template = null;
        for (final String line : (text == null ? "" : text).split("\\R", -1)) {
            if (SEPARATOR.matcher(line).matches()) {
                add(result, current.toString(), template);
                current.setLength(0);
                template = null;
                continue;
            }
            final Matcher source = SOURCE.matcher(line);
            if (source.matches()) {
                final String path = source.group(1);
                // the first segment is the name of the chart, the rest the template inside it
                template = path.contains("/") ? path.substring(path.indexOf('/') + 1) : path;
            }
            current.append(line).append('\n');
        }
        add(result, current.toString(), template);
        return result;
    }

    private void add(final List<Document> result, final String text, final String template) {
        if (text.isBlank()) {
            return;
        }
        try {
            final Object content = mapper.readValue(text, Object.class);
            if (content instanceof Map<?, ?> map && !map.isEmpty()) {
                result.add(new Document(mapper.convertValue(map, new TypeReference<LinkedHashMap<String, Object>>() {
                }), template));
            }
        } catch (final JsonProcessingException e) {
            // a document the tool rendered but YAML cannot read is left out; the chart is reported as rendered
        }
    }

    /**
     * The document as YAML to show; the values below {@code data} and {@code stringData} of a secret are replaced by
     * a mask, so that only their keys remain.
     *
     * @param document the document
     * @return the text; empty if it cannot be written
     */
    public String masked(final Document document) {
        final Map<String, Object> content = new LinkedHashMap<>(document.content());
        if ("Secret".equals(content.get("kind"))) {
            for (final String field : List.of("data", "stringData")) {
                if (content.get(field) instanceof Map<?, ?> values) {
                    final Map<String, Object> keys = new LinkedHashMap<>();
                    values.keySet().forEach(key -> keys.put(String.valueOf(key), MASK));
                    content.put(field, keys);
                }
            }
        }
        try {
            return writer.writeValueAsString(content);
        } catch (final JsonProcessingException e) {
            return "";
        }
    }

    /**
     * One document.
     *
     * @param content  the tree
     * @param template the template inside the chart; {@code null} if not noted
     */
    public record Document(Map<String, Object> content, String template) {
    }
}
