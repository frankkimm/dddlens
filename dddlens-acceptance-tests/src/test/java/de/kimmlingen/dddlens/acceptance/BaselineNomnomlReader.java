package de.kimmlingen.dddlens.acceptance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test helper: reads the types and edges of a written nomnoml domain diagram, to compare the diagrams of
 * DomainLifeCycles with those dddlens builds itself. Only used in tests; dddlens never reads diagram text.
 *
 * <p>
 * Types come from the marker comments ({@code // !!! com.example.Order !!!}). An edge is described by the names of its
 * ends and the kind of its label: the stereotype of the label ({@code <<calls>>}, {@code <<provides>>} …) or the
 * field name of a part. Inheritance is read in both notations ({@code [A] <:- [B]} and {@code [B] --:> [A]}).
 * </p>
 */
final class BaselineNomnomlReader {

    private static final Pattern MARKER = Pattern.compile("^// !!! ([\\w.$]+) !!!$");

    private static final Pattern NODE = Pattern.compile("\\[<\\w+>\\s*(?:⟦[^⟧]*⟧ )?([^\\[\\]<|]+?) <<\\w+>>\\]");

    private static final Pattern LABEL = Pattern.compile("\\[<label> ([^\\]]*)\\]");

    private BaselineNomnomlReader() {
    }

    /**
     * Content of a diagram.
     *
     * @param types qualified names of the types with a box
     * @param edges edges as {@code from -> to : kind}
     */
    record Content(SortedSet<String> types, SortedSet<String> edges) {
    }

    /**
     * Reads a diagram.
     *
     * @param file the nomnoml file
     * @return types and edges
     * @throws IOException if the file cannot be read
     */
    static Content read(final Path file) throws IOException {
        final SortedSet<String> types = new TreeSet<>();
        final SortedSet<String> edges = new TreeSet<>();
        for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            final Matcher marker = MARKER.matcher(line);
            if (marker.matches()) {
                types.add(marker.group(1));
                continue;
            }
            final List<String> nodes = new ArrayList<>();
            final Matcher node = NODE.matcher(line);
            while (node.find()) {
                nodes.add(node.group(1).strip());
            }
            if (nodes.size() != 2 || line.startsWith("[<LG")) {
                continue;
            }
            final Matcher label = LABEL.matcher(line);
            final String text = label.find() ? label.group(1).strip() : "";
            if (line.contains("<:-")) {
                edges.add(nodes.get(1) + " -> " + nodes.get(0) + " : inherits");
            } else if (line.contains("--:>")) {
                edges.add(nodes.get(0) + " -> " + nodes.get(1) + " : inherits");
            } else if (line.contains("<--") || line.contains(" <-")) {
                edges.add(nodes.get(1) + " -> " + nodes.get(0) + " : " + kind(text));
            } else {
                edges.add(nodes.get(0) + " -> " + nodes.get(1) + " : " + kind(text));
            }
        }
        return new Content(types, edges);
    }

    private static String kind(final String label) {
        if (label.isEmpty()) {
            return "plain";
        }
        if (label.startsWith("<<")) {
            return label.substring(0, label.indexOf(">>") + 2);
        }
        return label.split(" ")[0];
    }
}
