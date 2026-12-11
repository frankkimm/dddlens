package de.kimmlingen.dddlens.testsupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Compares two model exports apart from where the facts came from: the source of a role (code, rule, class entry or
 * convention), the sources of overruled roles, the basis of the part of a type, the generator and the basis of the
 * run. Two exports with the same model and a different origin of its facts are equal.
 */
public final class ModelComparison {

    /** Fields that name where a fact came from, by the field that holds them. */
    private static final Map<String, Set<String>> ORIGIN = Map.of(
        "roles", Set.of("source"),
        "overruled", Set.of("source"),
        "partition", Set.of("basis"));

    /** Fields of the export itself that name the run, not the model. */
    private static final Set<String> RUN = Set.of("generator", "basis");

    /** Lists whose order says where an entry came from, not what it means: compared as sets. */
    private static final Set<String> UNORDERED = Set.of("ignoredPackages", "ignoredClasses", "scopePackages");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ModelComparison() {
    }

    /**
     * Compares two model exports.
     *
     * @param before the export before
     * @param after  the export after
     * @return the differences as paths with both values; empty if the models are the same
     */
    public static List<String> differences(final Path before, final Path after) {
        final JsonNode first = withoutOrigin(read(before));
        final JsonNode second = withoutOrigin(read(after));
        final List<String> differences = new ArrayList<>();
        compare("", first, second, differences);
        return differences;
    }

    /**
     * Compares two model exports from the command line and lists the differences.
     *
     * @param args the two exports
     */
    public static void main(final String[] args) {
        if (args.length != 2) {
            System.err.println("Usage: ModelComparison <model.json before> <model.json after>");
            System.exit(2);
        }
        final List<String> differences = differences(Path.of(args[0]), Path.of(args[1]));
        differences.stream().limit(200).forEach(System.out::println);
        System.out.println(differences.isEmpty() ? "same model" : differences.size() + " differences");
        System.exit(differences.isEmpty() ? 0 : 1);
    }

    private static JsonNode read(final Path file) {
        try {
            return MAPPER.readTree(file.toFile());
        } catch (final IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private static JsonNode withoutOrigin(final JsonNode export) {
        if (export instanceof ObjectNode object) {
            RUN.forEach(object::remove);
        }
        strip(export, null);
        return export;
    }

    private static void strip(final JsonNode node, final String holder) {
        if (node instanceof ObjectNode object) {
            if (holder != null && ORIGIN.containsKey(holder)) {
                ORIGIN.get(holder).forEach(object::remove);
            }
            final Iterator<Map.Entry<String, JsonNode>> fields = object.fields();
            while (fields.hasNext()) {
                final Map.Entry<String, JsonNode> field = fields.next();
                strip(field.getValue(), field.getKey());
                if (UNORDERED.contains(field.getKey()) && field.getValue() instanceof ArrayNode list) {
                    final List<JsonNode> sorted = new ArrayList<>();
                    list.forEach(sorted::add);
                    sorted.sort(Comparator.comparing(JsonNode::toString));
                    list.removeAll();
                    sorted.forEach(list::add);
                }
            }
        } else if (node instanceof ArrayNode array) {
            array.forEach(element -> strip(element, holder));
        }
    }

    private static void compare(final String path, final JsonNode first, final JsonNode second,
            final List<String> differences) {
        if (first.equals(second)) {
            return;
        }
        if (first.isObject() && second.isObject()) {
            final Set<String> names = new TreeSet<>();
            first.fieldNames().forEachRemaining(names::add);
            second.fieldNames().forEachRemaining(names::add);
            for (final String name : names) {
                compare(path + "." + name, first.path(name), second.path(name), differences);
            }
        } else if (first.isArray() && second.isArray() && first.size() == second.size()) {
            for (int index = 0; index < first.size(); index++) {
                compare(path + "[" + key(first.get(index), index) + "]", first.get(index), second.get(index),
                    differences);
            }
        } else {
            differences.add(path + ": " + abbreviated(first) + " -> " + abbreviated(second));
        }
    }

    private static String key(final JsonNode element, final int index) {
        final JsonNode name = element.path("name");
        return name.isTextual() ? name.asText() : String.valueOf(index);
    }

    private static String abbreviated(final JsonNode node) {
        final String text = node.isMissingNode() ? "(missing)" : node.toString();
        return text.length() > 160 ? text.substring(0, 157) + "..." : text;
    }
}
