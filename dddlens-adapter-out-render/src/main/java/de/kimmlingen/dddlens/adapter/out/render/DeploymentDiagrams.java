package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import de.kimmlingen.dddlens.domain.system.ProcessEnvironments;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The diagram of the tree of resources of each application in each environment, drawn from
 * {@link ResourceTreeDrawing} so that it shows the same as the web UI: the sources on the left, the frame of each
 * namespace on the right with one row per group of resources, each resource as a card with icon, kind, name and up to
 * two lines, findings in red, and links into the sources.
 */
final class DeploymentDiagrams {

    /** Colour of the icons. */
    static final String ICON_COLOUR = "#326ce5";

    private static final Map<String, String> GERMAN = Map.of("title", "Betrieb", "WORKLOAD", "Workload", "ACCESS",
        "Service und Zugang", "CONFIGURATION", "Konfiguration", "NETWORK", "Netz und Mesh", "OBSERVATION",
        "Beobachtung", "OTHER", "Weitere", "sources", "Quellen");

    private static final Map<String, String> ENGLISH = Map.of("title", "Operations", "WORKLOAD", "Workload",
        "ACCESS", "Service and access", "CONFIGURATION", "Configuration", "NETWORK", "Network and mesh",
        "OBSERVATION", "Observation", "OTHER", "Other", "sources", "Sources");

    private final SystemModel system;
    private final Map<String, String> texts;
    private final SourceCopies copies;

    /**
     * Creates the diagrams of a system.
     *
     * @param system the system
     * @param texts  the texts in the language of the output
     * @param copies the copies of the fetched repositories, for links where the hosting service offers no web view
     */
    DeploymentDiagrams(final SystemModel system, final SystemTexts texts, final SourceCopies copies) {
        this.system = system;
        this.texts = "de".equals(texts.language()) ? GERMAN : ENGLISH;
        this.copies = copies == null ? SourceCopies.NONE : copies;
    }

    /**
     * Returns one diagram per application and environment it is delivered in, in the order of the environments and
     * applications.
     *
     * @return the diagrams; empty without deliveries
     */
    List<FrontendDiagrams.Texts> diagrams() {
        final List<FrontendDiagrams.Texts> result = new ArrayList<>();
        for (final DeploymentModel.Placement placement : system.deployment().placements()) {
            final ResourceTreeDrawing drawing = ResourceTreeDrawing.of(system.deployment(), placement.environment(),
                placement.application(), system.findings(), ProcessEnvironments.processes(system.processLinks(),
                    placement.application()));
            if (!drawing.isEmpty()) {
                result.add(new FrontendDiagrams.Texts(drawing.id(), texts.get("title") + " – "
                    + placement.application() + " – " + placement.environment(), nomnoml(drawing), plantUml(drawing),
                    links(drawing)));
            }
        }
        return result;
    }

    private String nomnoml(final ResourceTreeDrawing drawing) {
        final List<String> lines = new ArrayList<>(List.of("#direction: right", "#spacing: 60", "#padding: 10",
            "#.finding: stroke=#c62828 dashed", "#.source: fill=#eef3fd"));
        final Map<String, String> boxes = new LinkedHashMap<>();
        for (final ResourceTreeDrawing.Card card : drawing.sources()) {
            boxes.put(card.id(), box(card, "source"));
        }
        for (final ResourceTreeDrawing.Frame frame : drawing.frames()) {
            final List<String> rows = new ArrayList<>();
            for (final ResourceTreeDrawing.Row row : frame.rows()) {
                final List<String> cards = new ArrayList<>();
                row.cards().forEach(card -> {
                    final String box = box(card, card.findings().isEmpty() ? null : "finding");
                    boxes.put(card.id(), box);
                    cards.add(box);
                });
                // nodes side by side in a compartment are separated like lines, otherwise nomnoml cannot read them
                rows.add("[<package> " + clean(texts.get(row.group().name())) + "|" + String.join(";", cards) + "]");
            }
            final String namespace = "[<frame> " + clean(frame.namespace()) + "|" + String.join(";", rows) + "]";
            boxes.put("namespace:" + frame.namespace(), "[" + clean(frame.namespace()) + "]");
            lines.add(namespace);
        }
        drawing.sources().forEach(card -> lines.add(boxes.get(card.id())));
        for (final ResourceTreeDrawing.Edge edge : drawing.edges()) {
            // nomnoml connects only nodes outside the frames: the sources and the namespace they deliver into
            if (inside(edge.from()) || inside(edge.to())) {
                continue;
            }
            final String from = boxes.get(edge.from());
            final String to = boxes.get(edge.to());
            if (from != null && to != null) {
                lines.add(from + " -> " + to);
            }
        }
        return String.join("\n", lines);
    }

    /** Whether a card stands inside the frame of a namespace: a resource, named by namespace and key. */
    private static boolean inside(final String id) {
        return !id.startsWith("definition:") && !id.startsWith("chart:") && !id.startsWith("values:")
            && !id.startsWith("namespace:");
    }

    private static String box(final ResourceTreeDrawing.Card card, final String style) {
        final List<String> parts = new ArrayList<>();
        parts.add(clean(card.kind() + ": " + card.name()));
        card.lines().forEach(line -> parts.add(clean(line)));
        card.findings().forEach(finding -> parts.add(clean("! " + finding)));
        return "[" + (style == null ? "" : "<" + style + "> ") + String.join(";", parts) + "]";
    }

    private String plantUml(final ResourceTreeDrawing drawing) {
        final List<String> lines = new ArrayList<>(List.of("@startuml", "left to right direction",
            "skinparam shadowing false", "skinparam rectangleBorderColor #8a96a8",
            "skinparam rectangleBackgroundColor #ffffff", "skinparam frameBorderColor " + ICON_COLOUR,
            "skinparam packageBorderColor #c5cede", "skinparam packageFontStyle normal",
            "skinparam defaultFontName Arial"));
        final Set<String> kinds = new TreeSet<>();
        drawing.sources().forEach(card -> kinds.add(card.kind()));
        drawing.frames().forEach(frame -> frame.rows().forEach(row -> row.cards().forEach(card -> kinds.add(
            card.kind()))));
        kinds.add("Namespace");
        final Map<String, ResourceIcon> icons = system.deployment().icons();
        kinds.stream().map(icons::get).filter(icon -> icon != null && icon.sprite() != null)
            .forEach(icon -> lines.add(icon.sprite().strip()));
        final Map<String, String> aliases = new LinkedHashMap<>();
        lines.add("rectangle \"" + texts.get("sources") + "\" as sources {");
        for (final ResourceTreeDrawing.Card card : drawing.sources()) {
            lines.add("  " + card(card, alias(aliases, card.id()), icons));
        }
        lines.add("}");
        for (final ResourceTreeDrawing.Frame frame : drawing.frames()) {
            final String namespace = alias(aliases, "namespace:" + frame.namespace());
            lines.add("frame \"" + icon(icons, "Namespace") + quoted(frame.namespace()) + "\" as " + namespace
                + " {");
            String previous = null;
            for (final ResourceTreeDrawing.Row row : frame.rows()) {
                final String group = alias(aliases, "group:" + frame.namespace() + ":" + row.group());
                lines.add("  package \"" + quoted(texts.get(row.group().name())) + "\" as " + group + " {");
                row.cards().forEach(card -> lines.add("    " + card(card, alias(aliases, card.id()), icons)));
                lines.add("  }");
                if (previous != null) {
                    // the groups follow each other in their fixed order; with the direction from left to right
                    // "down" keeps that order and the frame compact
                    lines.add("  " + previous + " -[hidden]down-> " + group);
                }
                previous = group;
            }
            lines.add("}");
        }
        for (final ResourceTreeDrawing.Edge edge : drawing.edges()) {
            final String from = aliases.get(edge.from());
            final String to = aliases.get(edge.to());
            if (from != null && to != null) {
                lines.add(from + " --> " + to + (edge.label().isEmpty() ? "" : " : " + quoted(edge.label())));
            }
        }
        lines.add("@enduml");
        return String.join("\n", lines);
    }

    private String card(final ResourceTreeDrawing.Card card, final String alias,
            final Map<String, ResourceIcon> icons) {
        final StringBuilder label = new StringBuilder(icon(icons, card.kind())).append("<size:9>")
            .append(quoted(card.kind().toUpperCase(Locale.ROOT))).append("</size>\\n**")
            .append(quoted(card.name())).append("**");
        card.lines().forEach(line -> label.append("\\n<size:10>").append(quoted(line)).append("</size>"));
        card.findings().forEach(finding -> label.append("\\n<color:#c62828><size:10>⚠ ").append(quoted(finding))
            .append("</size></color>"));
        final String link = link(card.target());
        // PlantUML reads the link before the colour; the other order is a syntax error
        return "rectangle \"" + label + "\" as " + alias + (link == null ? "" : " [[" + link + "]]")
            + (card.findings().isEmpty() ? "" : " #line:c62828");
    }

    /** Per text of a card in the nomnoml form the target of its link into the sources. */
    private Map<String, String> links(final ResourceTreeDrawing drawing) {
        final Map<String, String> links = new LinkedHashMap<>();
        final List<ResourceTreeDrawing.Card> cards = new ArrayList<>(drawing.sources());
        drawing.frames().forEach(frame -> frame.rows().forEach(row -> cards.addAll(row.cards())));
        for (final ResourceTreeDrawing.Card card : cards) {
            final String link = link(card.target());
            if (link != null) {
                links.putIfAbsent(clean(card.kind() + ": " + card.name()), link);
            }
        }
        return links;
    }

    /** The target of a card: the web view of the hosting service at the fetched state; none without one. */
    private String link(final ResourceTreeDrawing.Target target) {
        if (target.kind() != ResourceTreeDrawing.Target.Kind.SOURCE) {
            return null;
        }
        final String state = target.source().commit() == null || target.source().commit().isEmpty()
            ? target.source().ref() : target.source().commit();
        return copies.target(SourceRef.file(target.source().repository(), state, target.source().path(),
            target.source().line(), null).link());
    }

    private static String icon(final Map<String, ResourceIcon> icons, final String kind) {
        final ResourceIcon icon = icons.containsKey(kind) ? icons.get(kind) : icons.get("Resource");
        return icon == null || icon.sprite() == null ? "" : "<$" + icon.spriteName() + "{scale=0.5,color="
            + ICON_COLOUR + "}> ";
    }

    private static String alias(final Map<String, String> aliases, final String id) {
        return aliases.computeIfAbsent(id, ignored -> "n" + (aliases.size() + 1));
    }

    /** A text without the characters nomnoml reads as structure. */
    private static String clean(final String text) {
        return text.replaceAll("[\\[\\]|;#]", "_");
    }

    private static String quoted(final String text) {
        return text.replace("\"", "'");
    }
}
