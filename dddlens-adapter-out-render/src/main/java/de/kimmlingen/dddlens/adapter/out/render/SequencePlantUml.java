package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Legend;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Writes a sequence as PlantUML: participants with stereotype colours and, if wanted, the abbreviation of their origin,
 * the steps, a legend of the stereotypes and abbreviations and a footer.
 */
final class SequencePlantUml {

    private static final Map<String, String> COLORS = Map.ofEntries(
        Map.entry("ApplicationService", "#EEE8D5"),
        Map.entry("DomainService", "#E0E0E0"),
        Map.entry("AggregateRoot", "#88FF88"),
        Map.entry("Entity", "#88AAFF"),
        Map.entry("Repository", "#C0C0C0"),
        Map.entry("OutboundService", "#C0C0C0"),
        Map.entry("QueryHandler", "#C0C0C0"),
        Map.entry("Adapter", "#F8CECC"),
        Map.entry("JpaRepository", "#C0C0C0"),
        Map.entry("EntityManager", "#C0C0C0"));

    /** Colours written only when a participant has the stereotype. */
    private static final Map<String, String> OPTIONAL_COLORS = Map.of("RestClient", "#EEE8D5");

    /** Order of the stereotypes in the legend, as in the class diagrams; others follow alphabetically. */
    private static final List<String> ORDER = List.of("AggregateRoot", "Entity", "ApplicationService",
        "DomainService", "Repository", "OutboundService", "QueryHandler", "Adapter", "JpaRepository", "RestClient");

    /**
     * How the sequence is written.
     *
     * @param legendTitle  title of the legend; {@code null} for a sequence without legend
     * @param rolesTitle   title of the stereotypes in a legend with further sections
     * @param layersTitle  title of the layers in the legend
     * @param modulesTitle title of the modules in the legend
     * @param layout       arrangement of the sections of the legend
     * @param placements   layer and module of the participants that are classes
     * @param showLayer    show the layer in front of the names
     * @param showModule   show the module in front of the names
     * @param layerName    name of a layer in the legend
     * @param footer       footer, empty for none
     */
    record Style(String legendTitle, String rolesTitle, String layersTitle, String modulesTitle, LegendLayout layout,
            Map<TypeRef, TypePlacement> placements, boolean showLayer, boolean showModule,
            Function<Layer, String> layerName, String footer) {

        /**
         * Creates a style with a legend of the stereotypes only, without abbreviations and footer.
         *
         * @param legendTitle title of the legend; {@code null} for none
         * @return the style
         */
        static Style rolesOnly(final String legendTitle) {
            return new Style(legendTitle, "", "", "", LegendLayout.HORIZONTAL, Map.of(), false, false, Layer::name,
                "");
        }
    }

    private SequencePlantUml() {
    }

    /**
     * Writes the sequence with a legend of the stereotypes.
     *
     * @param sequence    the sequence
     * @param title       title
     * @param legendTitle title of the legend; {@code null} for a sequence without legend
     * @return PlantUML text
     */
    static String write(final Sequence sequence, final String title, final String legendTitle) {
        return write(sequence, title, Style.rolesOnly(legendTitle));
    }

    /**
     * Writes the sequence.
     *
     * @param sequence the sequence
     * @param title    title
     * @param style    legend, abbreviations and footer
     * @return PlantUML text
     */
    static String write(final Sequence sequence, final String title, final Style style) {
        final List<String> out = new ArrayList<>();
        out.add("@startuml");
        out.add("title " + title);
        out.add("hide footbox");
        out.add("skinparam shadowing false");
        out.add("skinparam sequenceMessageAlign left");
        out.add("skinparam participant {");
        final Map<String, String> colors = new TreeMap<>(COLORS);
        sequence.participants().forEach(participant -> {
            if (OPTIONAL_COLORS.containsKey(participant.stereotype())) {
                colors.put(participant.stereotype(), OPTIONAL_COLORS.get(participant.stereotype()));
            }
        });
        colors.forEach((stereotype, color) -> out.add("  BackgroundColor<<" + stereotype + ">> " + color));
        out.add("}");
        final SortedSet<Layer> layers = new TreeSet<>(Layer.ARCHITECTURE_ORDER);
        final SortedSet<ModuleRef> modules = new TreeSet<>(Comparator.comparing(ModuleRef::name));
        sequence.participants().forEach(participant -> out.add("participant \""
            + name(participant, style, layers, modules) + "\" as " + participant.alias() + " <<"
            + participant.stereotype() + ">>"));
        sequence.steps().forEach(step -> out.add(line(step)));
        final List<String> stereotypes = sequence.participants().stream().map(Sequence.Participant::stereotype)
            .distinct()
            .sorted(Comparator.comparingInt(SequencePlantUml::rank).thenComparing(Comparator.naturalOrder()))
            .toList();
        if (style.legendTitle() != null) {
            out.addAll(PlantUmlLegend.lines(style.legendTitle(), style.rolesTitle(), stereotypes, colors, List.of(
                new Legend.Section(style.layersTitle(), layers.stream()
                    .map(layer -> layer.abbreviation() + " — " + style.layerName().apply(layer)).toList()),
                new Legend.Section(style.modulesTitle(), modules.stream()
                    .map(module -> module.abbreviation() + " — " + module.name()).toList())), style.layout()));
        }
        if (!style.footer().isEmpty()) {
            out.add("right footer " + style.footer());
        }
        out.add("@enduml");
        return String.join("\n", out) + "\n";
    }

    private static String name(final Sequence.Participant participant, final Style style, final SortedSet<Layer> layers,
            final SortedSet<ModuleRef> modules) {
        final TypePlacement placement = participant.type().map(style.placements()::get).orElse(null);
        if (placement == null) {
            return participant.name();
        }
        final String abbreviation = placement.abbreviation(style.showLayer(), style.showModule());
        if (abbreviation.isEmpty()) {
            return participant.name();
        }
        if (style.showLayer() && placement.layer() != null) {
            layers.add(placement.layer());
        }
        if (style.showModule() && placement.module() != null) {
            modules.add(placement.module());
        }
        return NomnomlWriter.MARK_OPEN + abbreviation + NomnomlWriter.MARK_CLOSE + " " + participant.name();
    }

    private static String line(final Sequence.Step step) {
        return switch (step.kind()) {
            case START -> "[-> " + step.to() + " : " + step.text();
            case CALL -> step.from() + " -> " + step.to() + " : " + step.text();
            case ACTIVATE -> "activate " + step.to();
            case DEACTIVATE -> "deactivate " + step.to();
            case NOTE -> "note right of " + step.to() + " : " + step.text();
        };
    }

    private static int rank(final String stereotype) {
        final int index = ORDER.indexOf(stereotype);
        return index < 0 ? ORDER.size() : index;
    }
}
