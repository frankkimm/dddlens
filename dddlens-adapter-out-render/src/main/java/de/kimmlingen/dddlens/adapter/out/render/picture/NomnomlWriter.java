package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Writes a class diagram as nomnoml text.
 *
 * <p>
 * The header defines the style classes of the family; the legend follows the header, so that it appears top left. A
 * box is written as {@code [<style> name <<Stereotype>> | compartment | ... ]}, an edge between the references of its
 * ends. With the frames on the left, the direction is {@code right} and every edge outside the frames is written
 * backwards, so that the frames end up in the first column.
 * </p>
 */
public final class NomnomlWriter {

    /** Comment line that carries the footer. */
    public static final String FOOTER_COMMENT = "// versions: ";

    /** Opening bracket of an abbreviation; nomnoml cannot escape square brackets in node texts. */
    public static final String MARK_OPEN = "⟦";

    /** Closing bracket of an abbreviation. */
    public static final String MARK_CLOSE = "⟧";

    /** Entries of a text section of the legend per column. */
    public static final int ENTRIES_PER_COLUMN = 8;

    private static final String LEGEND_STYLE = "#.LG:fill=#FFFFFF italic";

    private static final String SECTION_STYLE = "#.LGS:fill=#FFFFFF";

    private static final List<String> DOMAIN_HEADER = List.of(
        "#.AF:visual=frame align=left",
        "#.AS:bold",
        "#.DS:fill=#E0E0E0 bold",
        "#.R:fill=#C0C0C0 bold",
        "#.OS:fill=#C0C0C0 bold",
        "#.QH:fill=#C0C0C0 bold",
        "#.PP:fill=#D5E8D4 bold",
        "#.SP:fill=#FFE6CC bold",
        "#.PT:fill=#FFF2CC bold",
        "#.VO:fill=#FFFFCC bold",
        "#.V:fill=#FFFFCC bold",
        "#.I:fill=#FFFFCC bold",
        "#.E:fill=#88AAFF bold",
        "#.RM:fill=#FFCCE5 bold",
        "#.APM:fill=#E1D5E7 bold",
        "#.DC:fill=#FFB266 bold",
        "#.DE:fill=#CCFFFF bold",
        "#font:Helvetica",
        "#direction:down",
        "#acycler: greedy",
        "#ranker: network-simplex",
        "#background: transparent");

    private static final List<String> ADAPTER_STYLES = List.of(
        "#.CT:fill=#D5E8D4 bold",
        "#.API:fill=#EEE8D5 bold",
        "#.AM:fill=#DAE8FC bold",
        "#.AD:fill=#F8CECC bold",
        "#.JR:fill=#C0C0C0 bold",
        "#.JE:fill=#FFE6CC bold",
        "#.JK:fill=#FFF2CC bold",
        "#.TB:fill=#FFF2CC bold",
        "#.AR:fill=#88FF88 bold",
        "#.E:fill=#88AAFF bold",
        "#.VO:fill=#FFFFCC bold",
        "#.V:fill=#FFFFCC bold",
        "#.I:fill=#FFFFCC bold",
        "#.DC:fill=#FFB266 bold",
        "#.DE:fill=#CCFFFF bold",
        "#.AS:bold",
        "#.DS:fill=#E0E0E0 bold",
        "#.R:fill=#C0C0C0 bold",
        "#.OS:fill=#C0C0C0 bold",
        "#.QH:fill=#C0C0C0 bold",
        "#.RM:fill=#FFCCE5 bold",
        "#.ND:fill=#EAEAEA");

    /** Styles of adapter diagrams written only when a box of the style class is in the diagram. */
    private static final Map<String, String> ADAPTER_CONDITIONAL_STYLES = Map.of(
        "RC", "#.RC:fill=#EEE8D5 bold",
        "PP", "#.PP:fill=#D5E8D4 bold",
        "SP", "#.SP:fill=#FFE6CC bold",
        "PT", "#.PT:fill=#FFF2CC bold",
        "PA", "#.PA:fill=#DAE8FC bold",
        "SA", "#.SA:fill=#F8CECC bold",
        "APM", "#.APM:fill=#E1D5E7 bold",
        "MC", "#.MC:fill=#E6F2FF bold",
        "PS", "#.PS:fill=#FFF4E5 bold",
        "PN", "#.PN:fill=#FFFFFF dashed");

    /**
     * Writes a diagram.
     *
     * @param diagram the diagram
     * @return nomnoml text ending with a line break
     */
    public String write(final ClassDiagram diagram) {
        final List<String> lines = new ArrayList<>(header(diagram));
        final Map<String, Item> elements = diagram.elements();
        if (diagram.family() == ClassDiagram.Family.ADAPTER) {
            lines.add("");
            diagram.items().stream().filter(Box.class::isInstance)
                .forEach(item -> lines.addAll(box((Box) item)));
            lines.add("");
            diagram.items().stream().filter(Edge.class::isInstance)
                .forEach(item -> lines.add(edge((Edge) item, elements, false)));
        } else {
            for (final Item item : diagram.items()) {
                write(item, elements, diagram.layout().aggregatesLeft(), lines);
            }
        }
        if (!diagram.legend().isEmpty()) {
            addLegend(lines, diagram.legend());
        }
        final String text = String.join("\n", lines) + "\n";
        return diagram.footer().isEmpty() ? text : FOOTER_COMMENT + diagram.footer() + "\n" + text;
    }

    private static List<String> header(final ClassDiagram diagram) {
        if (diagram.family() == ClassDiagram.Family.DOMAIN) {
            final List<String> header = new ArrayList<>(DOMAIN_HEADER);
            if (diagram.layout().aggregatesLeft()) {
                header.replaceAll(line -> line.startsWith("#direction:") ? "#direction: right" : line);
            }
            return header;
        }
        final boolean useCase = diagram.family() == ClassDiagram.Family.USE_CASE
            || diagram.family() == ClassDiagram.Family.MODULES || diagram.family() == ClassDiagram.Family.PROCESS_MAP;
        final List<String> header = new ArrayList<>();
        if (useCase || diagram.family() == ClassDiagram.Family.FRONTEND) {
            header.add(DOMAIN_HEADER.getFirst());
        }
        header.addAll(ADAPTER_STYLES);
        diagram.boxes().stream().map(Box::style).distinct().sorted().filter(ADAPTER_CONDITIONAL_STYLES::containsKey)
            .forEach(style -> header.add(ADAPTER_CONDITIONAL_STYLES.get(style)));
        header.add("#font: Helvetica");
        header.add(useCase ? "#direction: right" : "#direction: down");
        header.add("#background: transparent");
        return header;
    }

    private static void write(final Item item, final Map<String, Item> elements, final boolean aggregatesLeft,
            final List<String> lines) {
        switch (item) {
            case Box box -> lines.addAll(box(box));
            case Frame frame -> {
                lines.add("[<" + frame.style() + "> " + frame.title() + " <<" + frame.stereotype() + ">>|");
                // Inside the frames the edges keep their direction.
                frame.items().forEach(inner -> write(inner, elements, false, lines));
                lines.add("]");
            }
            case Edge edge -> lines.add(edge(edge, elements, aggregatesLeft));
        }
    }

    /**
     * Writes a box.
     *
     * @param box the box
     * @return its lines, preceded by the marker comment if it has one
     */
    static List<String> box(final Box box) {
        final List<String> lines = new ArrayList<>();
        if (!box.origin().isEmpty()) {
            lines.add("// !!! " + box.origin() + " !!!");
        }
        final String head = "[<" + box.style() + "> " + markedName(box) + " <<" + box.stereotype() + ">>";
        final List<List<String>> compartments = box.writtenCompartments();
        if (compartments.isEmpty()) {
            lines.add(head + " ]");
            return lines;
        }
        lines.add(head + " |");
        for (int i = 0; i < compartments.size(); i++) {
            if (i > 0) {
                lines.add("|");
            }
            lines.addAll(compartments.get(i));
        }
        lines.add("]");
        return lines;
    }

    /**
     * Writes an edge.
     *
     * @param edge      the edge
     * @param elements  boxes and frames by key
     * @param backwards {@code true} to write it from its end to its start
     * @return the line
     */
    static String edge(final Edge edge, final Map<String, Item> elements, final boolean backwards) {
        final List<String> tokens = tokens(edge, elements);
        if (!backwards) {
            return tokens.size() == 3 ? tokens.get(0) + "  " + tokens.get(1) + " " + tokens.get(2)
                : tokens.get(0) + "  " + tokens.get(1) + tokens.get(2) + " " + tokens.get(3) + " " + tokens.get(4);
        }
        final List<String> reversed = new ArrayList<>();
        for (int i = tokens.size() - 1; i >= 0; i--) {
            reversed.add(i % 2 == 0 ? tokens.get(i) : mirror(tokens.get(i)));
        }
        return String.join("  ", reversed);
    }

    /**
     * Returns the parts of an edge as written forwards: references and arrows, with the label box between two arrow
     * halves. An implementation is written from the interface.
     */
    private static List<String> tokens(final Edge edge, final Map<String, Item> elements) {
        final String from = reference(elements.get(edge.from()));
        final String to = reference(elements.get(edge.to()));
        final String text = edge.text();
        if (edge.kind() == Edge.Kind.IMPLEMENTS) {
            return List.of(to, "<:--", from);
        }
        if (text.isEmpty()) {
            return List.of(from, edge.kind().symbol(), to);
        }
        final boolean composition = edge.kind() == Edge.Kind.CONTAINS;
        final String symbol = edge.kind().symbol();
        final String start = composition ? "+-" : symbol.startsWith("--") ? "--" : "-";
        final String end = composition ? "-" : symbol;
        return List.of(from, start, "[<label> " + escaped(text) + "]", end, to);
    }

    /**
     * A text inside a box of nomnoml, escaped with a backslash where nomnoml would end the line, e.g. the type of an
     * action {@code [Checkout] Place Order}; nomnoml shows the text unchanged.
     *
     * @param text the text
     * @return the text with {@code \}, square brackets, {@code |} and {@code ;} escaped
     */
    static String escaped(final String text) {
        final StringBuilder result = new StringBuilder(text.length());
        for (final char c : text.toCharArray()) {
            if (c == '\\' || c == '[' || c == ']' || c == '|' || c == ';') {
                result.append('\\');
            }
            result.append(c);
        }
        return result.toString();
    }

    /**
     * Returns the reference to a box or frame in an edge.
     *
     * @param element the box or frame
     * @return the reference
     */
    static String reference(final Item element) {
        return switch (element) {
            case Box box -> "[<" + box.style() + ">" + markedName(box) + " <<" + box.stereotype() + ">>]";
            case Frame frame -> "[<" + frame.style() + "> " + frame.title() + " <<" + frame.stereotype() + ">>]";
            case Edge edge -> throw new IllegalArgumentException("no reference to an edge: " + edge);
        };
    }

    /**
     * Returns the name of a box with its abbreviation in front.
     *
     * @param box the box
     * @return e.g. {@code ⟦in:app⟧ PlaceOrderUseCase}
     */
    static String markedName(final Box box) {
        return box.mark().isEmpty() ? box.name() : MARK_OPEN + box.mark() + MARK_CLOSE + " " + box.name();
    }

    private static String mirror(final String arrow) {
        final StringBuilder mirrored = new StringBuilder(arrow).reverse();
        for (int i = 0; i < mirrored.length(); i++) {
            final char c = mirrored.charAt(i);
            mirrored.setCharAt(i, c == '<' ? '>' : c == '>' ? '<' : c);
        }
        return mirrored.toString();
    }

    /**
     * Adds the legend box after the header and its style classes after the last style class.
     */
    private static void addLegend(final List<String> lines, final Legend legend) {
        lines.replaceAll(line -> "#ranker: longest-path".equals(line) ? "#ranker: network-simplex" : line);
        final boolean divided = legend.divided();
        addStyle(lines, LEGEND_STYLE);
        if (divided) {
            addStyle(lines, SECTION_STYLE);
        }
        final List<String> roles = legend.roles().stream()
            .map(role -> "[<" + role.style() + "> " + role.stereotype() + "]").toList();
        final List<String> block = new ArrayList<>();
        block.add("[<LG> " + legend.title() + " |");
        if (!divided) {
            block.addAll(roles);
            legend.writtenSections().forEach(section -> block.addAll(section.entries()));
        } else {
            final List<List<String>> boxes = new ArrayList<>();
            if (!roles.isEmpty()) {
                boxes.add(section(legend.rolesTitle(), roles));
            }
            for (final Legend.Section section : legend.writtenSections()) {
                for (int from = 0; from < section.entries().size(); from += ENTRIES_PER_COLUMN) {
                    boxes.add(section(section.title(), section.entries().subList(from,
                        Math.min(from + ENTRIES_PER_COLUMN, section.entries().size()))));
                }
            }
            for (int i = 0; i < boxes.size(); i++) {
                if (i > 0 && legend.layout() == LegendLayout.VERTICAL) {
                    block.add("|");
                }
                block.addAll(boxes.get(i));
            }
        }
        block.add("]");
        int header = 0;
        while (header < lines.size() && lines.get(header).startsWith("#")) {
            header++;
        }
        lines.addAll(header, block);
    }

    private static List<String> section(final String title, final List<String> entries) {
        final List<String> box = new ArrayList<>();
        box.add("[<LGS> " + title + " |");
        box.addAll(entries);
        box.add("]");
        return box;
    }

    private static void addStyle(final List<String> lines, final String style) {
        if (lines.contains(style)) {
            return;
        }
        int lastStyle = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("#.")) {
                lastStyle = i + 1;
            }
        }
        lines.add(lastStyle, style);
    }
}
