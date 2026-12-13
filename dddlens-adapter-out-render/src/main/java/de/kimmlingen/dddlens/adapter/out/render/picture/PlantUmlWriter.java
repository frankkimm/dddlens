package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Writes a class diagram as PlantUML text.
 *
 * <p>
 * Boxes become classes with the colour of their stereotype, frames become packages, edges keep the decorations of
 * their kind. A class in a frame gets a name unique per frame, so that the same type may appear in several frames;
 * edges at a frame end at its root, the class of the same name in the frame. Frames come first, the most referenced
 * first, because Graphviz takes the order as starting point. With the frames on the left the direction is left to
 * right; edges inside frames point down, and invisible edges keep frames and loose classes in order.
 * </p>
 */
public final class PlantUmlWriter {

    private static final Pattern SIMPLE_NAME = Pattern.compile("[\\w.$]+");

    /** Colours of the stereotypes. */
    private static final Map<String, String> COLORS = Map.ofEntries(
        Map.entry("AggregateRoot", "#88FF88"),
        Map.entry("Entity", "#88AAFF"),
        Map.entry("ValueObject", "#FFFFCC"),
        Map.entry("Identity", "#FFFFCC"),
        Map.entry("Enum", "#FFFFCC"),
        Map.entry("DomainEvent", "#CCFFFF"),
        Map.entry("DomainCommand", "#FFB266"),
        Map.entry("Query", "#FFB266"),
        Map.entry("ApplicationService", "#EEE8D5"),
        Map.entry("DomainService", "#E0E0E0"),
        Map.entry("Repository", "#C0C0C0"),
        Map.entry("OutboundService", "#C0C0C0"),
        Map.entry("QueryHandler", "#C0C0C0"),
        Map.entry("ReadModel", "#FFCCE5"),
        Map.entry("NonDomain", "#EAEAEA"),
        Map.entry("Dto", "#EAEAEA"),
        Map.entry("Controller", "#D5E8D4"),
        Map.entry("Api", "#EEE8D5"),
        Map.entry("ApiModel", "#DAE8FC"),
        Map.entry("ApiEnum", "#DAE8FC"),
        Map.entry("Adapter", "#F8CECC"),
        Map.entry("JpaRepository", "#C0C0C0"),
        Map.entry("JpaEntity", "#FFE6CC"),
        Map.entry("JpaKey", "#FFF2CC"),
        Map.entry("CollectionTable", "#FFF2CC"),
        Map.entry("Table", "#FFF2CC"));

    /** Colours of the diagrams of frontends; declared only in diagrams that use them. */
    private static final Map<String, String> FRONTEND_COLORS = Map.of(
        "Route", "#D5E8D4",
        "Component", "#DAE8FC",
        "FrontendService", "#EEE8D5",
        "Store", "#FFCCE5",
        "Operation", "#FFF2CC",
        "Endpoint", "#F8CECC");

    /** Colours of the process map; declared only in diagrams that use them. */
    private static final Map<String, String> PROCESS_COLORS = Map.of(
        "Process", "#FFF4E5",
        "ProcessNotDeployed", "#FFFFFF",
        "Application", "#DAE8FC");

    /** Colours of the hexagonal stereotypes; declared only in diagrams that use them. */
    private static final Map<String, String> HEXAGONAL_COLORS = Map.of(
        "PrimaryPort", "#D5E8D4",
        "SecondaryPort", "#FFE6CC",
        "Port", "#FFF2CC",
        "PrimaryAdapter", "#DAE8FC",
        "SecondaryAdapter", "#F8CECC");

    /**
     * Writes a diagram.
     *
     * @param diagram the diagram
     * @return PlantUML text ending with a line break
     */
    public String write(final ClassDiagram diagram) {
        return new Run(diagram).write();
    }

    /** One writing of one diagram: the PlantUML names are given in writing order. */
    private static final class Run {

        private final ClassDiagram diagram;
        private final Map<String, Item> elements;
        private final boolean aggregatesLeft;
        private final Map<String, String> inFrame = new HashMap<>();
        private final Map<String, String> global = new HashMap<>();
        private final Map<String, List<String>> frameBlocks = new LinkedHashMap<>();
        private final List<String> classes = new ArrayList<>();
        private final List<String> classAliases = new ArrayList<>();
        private final List<String> edges = new ArrayList<>();
        private final List<String[]> edgeEnds = new ArrayList<>();

        Run(final ClassDiagram diagram) {
            this.diagram = diagram;
            this.elements = diagram.elements();
            this.aggregatesLeft = diagram.layout().aggregatesLeft();
        }

        String write() {
            final List<String> out = new ArrayList<>();
            out.add("@startuml");
            // Graphviz ranks clusters with "newrank": without it, large diagrams with many frames end with "trouble in
            // init_rank" and frames lying on top of each other. PlantUML passes only graph attributes starting with
            // layout, so newrank follows it on the same line.
            out.add("!pragma graphattributes layout=dot; newrank=true;");
            out.add("title " + diagram.title());
            out.add("set separator none");
            out.add("hide empty members");
            out.add("skinparam classAttributeIconSize 0");
            out.add("skinparam shadowing false");
            // straight edge segments with bends instead of curves, as in nomnoml
            out.add("skinparam linetype polyline");
            out.add("skinparam packageStyle frame");
            out.add("skinparam package {");
            out.add("  BackgroundColor #EEE8D5");
            out.add("}");
            out.add("skinparam class {");
            final Set<String> stereotypes = new HashSet<>();
            diagram.boxes().forEach(box -> stereotypes.add(box.stereotype()));
            final Map<String, String> colors = new TreeMap<>(COLORS);
            HEXAGONAL_COLORS.forEach((stereotype, color) -> {
                if (stereotypes.contains(stereotype)) {
                    colors.put(stereotype, color);
                }
            });
            FRONTEND_COLORS.forEach((stereotype, color) -> {
                if (stereotypes.contains(stereotype)) {
                    colors.put(stereotype, color);
                }
            });
            PROCESS_COLORS.forEach((stereotype, color) -> {
                if (stereotypes.contains(stereotype)) {
                    colors.put(stereotype, color);
                }
            });
            colors.forEach((stereotype, color) -> out.add("  BackgroundColor<<" + stereotype + ">> " + color));
            out.add("}");
            // With "left to right direction" PlantUML rotates the direction words: "left" then means "down".
            if (aggregatesLeft || diagram.family() == ClassDiagram.Family.PROCESS_MAP) {
                out.add("left to right direction");
            }
            for (final Item item : diagram.items()) {
                switch (item) {
                    case Frame frame -> frame(frame, null, 0,
                        frameBlocks.computeIfAbsent(frame.title(), title -> new ArrayList<>()));
                    case Box box -> {
                        if (writable(box)) {
                            final String alias = declare(null, box.name());
                            box(box, alias, "", classes);
                            classAliases.add(alias);
                        }
                    }
                    case Edge edge -> {
                        final String line = edge(edge, null, false, true);
                        if (line != null) {
                            edges.add(line);
                        }
                    }
                }
            }
            final List<String> orderedFrames = frameBlocks.keySet().stream()
                .sorted(Comparator.comparingLong((String frame) -> -references(frameTarget(frame))))
                .toList();
            orderedFrames.forEach(frame -> out.addAll(frameBlocks.get(frame)));
            out.addAll(classes);
            out.addAll(edges);
            if (aggregatesLeft && !orderedFrames.isEmpty()) {
                out.addAll(layoutHints(orderedFrames));
            }
            out.addAll(legend());
            if (!diagram.footer().isEmpty()) {
                out.add("right footer " + diagram.footer());
            }
            out.add("@enduml");
            return String.join("\n", out) + "\n";
        }

        private void frame(final Frame frame, final String outer, final int depth, final List<String> block) {
            final String indent = "  ".repeat(depth);
            block.add(indent + "package \"" + frame.title() + "\" as " + frameAlias(frame.title()) + " <<"
                + frame.stereotype() + ">> {");
            final String inner = "  ".repeat(depth + 1);
            for (final Item item : frame.items()) {
                switch (item) {
                    case Frame nested -> frame(nested, frame.title(), depth + 1, block);
                    case Box box -> {
                        if (writable(box)) {
                            box(box, declare(frame.title(), box.name()), inner, block);
                        }
                    }
                    case Edge edge -> {
                        final String line = edge(edge, frame.title(), true, false);
                        if (line != null) {
                            block.add(inner + line);
                        }
                    }
                }
            }
            block.add(indent + "}");
        }

        /**
         * A box without compartments is written only with a simple name, which PlantUML cannot misread; in the
         * diagram of the modules always, as module names have hyphens and a module only in an edge would leave its
         * layer.
         */
        private boolean writable(final Box box) {
            return diagram.family() == ClassDiagram.Family.MODULES || !box.writtenCompartments().isEmpty()
                || SIMPLE_NAME.matcher(box.name()).matches();
        }

        private void box(final Box box, final String alias, final String indent, final List<String> out) {
            final String name = NomnomlWriter.markedName(box);
            final List<List<String>> compartments = box.writtenCompartments();
            if (compartments.isEmpty()) {
                out.add(indent + "class \"" + name + "\" as " + alias + " <<" + box.stereotype() + ">>");
                return;
            }
            out.add(indent + "class \"" + name + "\" as " + alias + " <<" + box.stereotype() + ">> {");
            for (int compartment = 0; compartment < compartments.size(); compartment++) {
                if (compartment == 1) {
                    out.add(indent + "  --");
                }
                for (final String member : compartments.get(compartment)) {
                    if (!member.isBlank()) {
                        out.add(indent + "  " + member(member, compartment));
                    }
                }
            }
            out.add(indent + "}");
        }

        private static String member(final String line, final int compartment) {
            final String text = line.replaceFirst("^\\\\?[#o] \\+- ", "");
            if (compartment == 0 && !text.equals(line)) {
                return "{field} " + (line.startsWith("\\#") ? "<b>" + text + "</b>" : text);
            }
            return compartment == 0 ? "{field} " + text : "{method} " + text.replaceFirst("^\\+ ", "+");
        }

        /**
         * Writes an edge in the direction the nomnoml text has it.
         *
         * @param edge     the edge
         * @param frame    frame the edge is written in, or {@code null}
         * @param inFrame  {@code true} inside a frame
         * @param topLevel {@code true} outside all frames
         * @return the line
         */
        private String edge(final Edge edge, final String frame, final boolean inFrame, final boolean topLevel) {
            final boolean backwards = edge.kind() == Edge.Kind.IMPLEMENTS ^ (aggregatesLeft && topLevel);
            final String from = alias(elements.get(backwards ? edge.to() : edge.from()), frame);
            final String to = alias(elements.get(backwards ? edge.from() : edge.to()), frame);
            final Edge.End start = backwards ? edge.kind().head() : edge.kind().tail();
            final Edge.End end = backwards ? edge.kind().tail() : edge.kind().head();
            final String line = edge.kind().dashed() ? ".." : "--";
            final String direction = aggregatesLeft && inFrame && !from.equals(to) ? "left" : "";
            final String text = edge.text();
            if (topLevel) {
                edgeEnds.add(new String[] {from, to});
            }
            return from + " " + start(start) + line.charAt(0) + direction + line.charAt(1) + end(end) + " " + to
                + (text.isEmpty() ? "" : " : " + text.replace("<<", "«").replace(">>", "»"));
        }

        private static String start(final Edge.End end) {
            return switch (end) {
                case ARROW -> "<";
                case TRIANGLE -> "<|";
                case DIAMOND -> "*";
                case NONE -> "";
            };
        }

        private static String end(final Edge.End end) {
            return switch (end) {
                case ARROW -> ">";
                case TRIANGLE -> "|>";
                case DIAMOND -> "*";
                case NONE -> "";
            };
        }

        /** PlantUML name of the end of an edge: the copy in the frame first, then the first declaration. */
        private String alias(final Item element, final String frame) {
            if (element instanceof Frame target) {
                return frameTarget(target.title());
            }
            final String name = ((Box) element).name();
            final String local = frame == null ? null : inFrame.get(frame + "|" + name);
            return local != null ? local : global.getOrDefault(name, classAlias(name));
        }

        private String declare(final String frame, final String name) {
            final String alias = frame == null ? classAlias(name)
                : "C_" + frame.replaceAll("\\W", "_") + "__" + name.replaceAll("\\W", "_");
            if (frame != null) {
                inFrame.put(frame + "|" + name, alias);
            }
            global.putIfAbsent(name, alias);
            return alias;
        }

        /**
         * Returns the end of an edge at a frame: its root, the class of the same name in the frame, or the frame
         * itself if it has none.
         */
        private String frameTarget(final String frame) {
            final String root = "C_" + frame.replaceAll("\\W", "_") + "__" + frame.replaceAll("\\W", "_");
            return inFrame.containsValue(root) ? root : frameAlias(frame);
        }

        private long references(final String alias) {
            return edgeEnds.stream().filter(ends -> ends[0].equals(alias) || ends[1].equals(alias)).count();
        }

        private List<String> layoutHints(final List<String> frames) {
            final List<String> hints = new ArrayList<>();
            hints.add("' " + diagram.layout().hint());
            final String first = frameAlias(frames.getFirst());
            for (int k = 1; k < frames.size(); k++) {
                hints.add(frameAlias(frames.get(k - 1)) + " -[hidden]left- " + frameAlias(frames.get(k)));
            }
            final Set<String> heads = new HashSet<>();
            edgeEnds.forEach(ends -> heads.add(ends[1]));
            for (final String alias : classAliases) {
                if (!heads.contains(alias)) {
                    hints.add(first + " -[hidden]-> " + alias);
                }
            }
            return hints;
        }

        private List<String> legend() {
            final Legend legend = diagram.legend();
            if (legend.isEmpty()) {
                return List.of();
            }
            final Map<String, String> legendColors = new HashMap<>(HEXAGONAL_COLORS);
            legendColors.putAll(COLORS);
            final List<String> roleCells = legend.roles().stream()
                .map(role -> "<" + legendColors.getOrDefault(role.stereotype(), "#FFFFFF") + "> " + role.stereotype())
                .toList();
            final List<Legend.Section> texts = mergedSections(legend);
            final List<String> lines = new ArrayList<>();
            lines.add("legend top left");
            if (!legend.divided()) {
                lines.add("|= " + legend.title() + " |");
                (roleCells.isEmpty() ? texts.getFirst().entries() : roleCells)
                    .forEach(cell -> lines.add("|" + cell(cell) + " |"));
                lines.add("endlegend");
                return lines;
            }
            lines.add("<b>" + legend.title() + "</b>");
            final List<String> titles = new ArrayList<>();
            final List<List<String>> columns = new ArrayList<>();
            if (!roleCells.isEmpty()) {
                titles.add(legend.rolesTitle());
                columns.add(roleCells);
            }
            for (final Legend.Section section : texts) {
                final List<String> entries = section.entries();
                for (int from = 0; from < entries.size(); from += NomnomlWriter.ENTRIES_PER_COLUMN) {
                    titles.add(section.title());
                    columns.add(entries.subList(from, Math.min(from + NomnomlWriter.ENTRIES_PER_COLUMN,
                        entries.size())));
                }
            }
            if (legend.layout() == LegendLayout.VERTICAL && columns.size() > 1) {
                for (int c = 0; c < columns.size(); c++) {
                    lines.add("|= " + titles.get(c) + " |");
                    columns.get(c).forEach(cell -> lines.add("|" + cell(cell) + " |"));
                }
            } else {
                lines.add("|= " + String.join(" |= ", titles) + " |");
                final int rows = columns.stream().mapToInt(List::size).max().orElse(0);
                for (int r = 0; r < rows; r++) {
                    final StringBuilder row = new StringBuilder("|");
                    for (final List<String> column : columns) {
                        row.append(r < column.size() ? cell(column.get(r)) : " ").append(" |");
                    }
                    lines.add(row.toString());
                }
            }
            lines.add("endlegend");
            return lines;
        }

        /** Text sections of the same title are one column group, as their entries are split only when written. */
        private static List<Legend.Section> mergedSections(final Legend legend) {
            final Map<String, List<String>> merged = new LinkedHashMap<>();
            legend.writtenSections().forEach(section -> merged.computeIfAbsent(legend.divided() ? section.title()
                : "", title -> new ArrayList<>()).addAll(section.entries()));
            return merged.entrySet().stream().map(entry -> new Legend.Section(entry.getKey(), entry.getValue()))
                .toList();
        }

        private static String cell(final String text) {
            return text.startsWith("<") ? text : " " + text;
        }

        private static String classAlias(final String name) {
            return "C_" + name.replaceAll("\\W", "_");
        }

        private static String frameAlias(final String name) {
            return "F_" + name.replaceAll("\\W", "_");
        }
    }
}
