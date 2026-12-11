package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Legend;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.adapter.out.render.picture.PlantUmlWriter;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.PartRef;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Completes a class diagram as its display options say and writes it: abbreviations of layer, module and part in
 * front of the names, legend of the roles and of the abbreviations, title and footer.
 */
public final class PictureCompletion {

    private final NomnomlWriter nomnomlWriter = new NomnomlWriter();

    private final PlantUmlWriter plantUmlWriter = new PlantUmlWriter();

    /** Order of the stereotypes in the legend; others follow alphabetically. */
    static final List<String> ORDER = List.of(
        "AggregateRoot", "Entity", "ValueObject", "Identity", "Enum", "DomainEvent", "DomainCommand", "Query",
        "ApplicationService", "DomainService", "Repository", "OutboundService", "QueryHandler", "ReadModel",
        "ApplicationModel",
        "PrimaryPort", "SecondaryPort", "Port", "PrimaryAdapter", "SecondaryAdapter",
        "Controller", "Api", "ApiModel", "ApiEnum", "Adapter", "JpaRepository", "JpaEntity", "JpaKey",
        "CollectionTable", "Table", "Dto", "NonDomain");

    /**
     * Completes and writes a diagram.
     *
     * @param spec        specification with the display options in effect
     * @param picture     the diagram as built
     * @param environment configuration, placements and provenance
     * @param home        part the diagram belongs to; {@code null} for a diagram without part
     * @return the diagram with nomnoml and PlantUML text
     */
    public Diagram complete(final DiagramSpec spec, final ClassDiagram picture, final RenderingEnvironment environment,
            final PartRef home) {
        final DisplayProfile display = spec.display();
        final Labels labels = Labels.of(environment.configuration().output().language());
        ClassDiagram completed = picture;
        List<Legend.Section> sections = List.of();
        if (display.origin() != OriginDisplay.NONE || home != null) {
            final OriginLabels.Marks marks = new OriginLabels(environment.placements(), display.origin(), home)
                .marks(picture.boxes().stream().map(Box::name).toList());
            completed = completed.mapBoxes(box -> box.withMark(marks.byName().getOrDefault(box.name(), "")));
            sections = List.of(
                new Legend.Section(labels.get("legend.layers"), marks.layers().stream()
                    .map(layer -> layer.abbreviation() + " — " + layerName(layer, labels)).toList()),
                new Legend.Section(labels.get("legend.modules"), marks.modules().stream()
                    .map(module -> module.abbreviation() + " — " + module.name()).toList()),
                new Legend.Section(labels.get("report.parts."
                    + environment.configuration().partitions().kind().fileName()), marks.parts().stream()
                    .map(part -> part.abbreviation() + " — " + part.name()).toList()));
        }
        final Legend legend = display.legend() ? new Legend(labels.get("legend"), labels.get("legend.roles"),
            roles(completed), sections, display.legendLayout()) : Legend.NONE;
        final String title = environment.configuration().output().titleOf(spec.title());
        final String footer = environment.provenance().footer(display.versions().showsProject(),
            display.versions().showsDddlens());
        completed = completed.completed(title, footer, legend);
        return new Diagram(spec, nomnomlWriter.write(completed), plantUmlWriter.write(completed), null);
    }

    /**
     * Returns the roles of the boxes in the order of the legend: the first style of every stereotype, ranked by the
     * fixed order of the roles, others by name.
     */
    private static List<Legend.Role> roles(final ClassDiagram diagram) {
        final Map<String, String> used = new LinkedHashMap<>();
        diagram.boxes().forEach(box -> used.putIfAbsent(box.stereotype(), box.style()));
        return used.entrySet().stream()
            .sorted(Comparator.comparingInt((Map.Entry<String, String> entry) -> rank(entry.getKey()))
                .thenComparing(Map.Entry::getKey))
            .map(entry -> new Legend.Role(entry.getValue(), entry.getKey())).toList();
    }

    /**
     * Ranks a stereotype in the fixed order of the legend.
     *
     * @param stereotype stereotype
     * @return position; unknown stereotypes last
     */
    static int rank(final String stereotype) {
        final int index = ORDER.indexOf(stereotype);
        return index < 0 ? ORDER.size() : index;
    }

    private static String layerName(final Layer layer, final Labels labels) {
        return layer.isDefault() ? labels.get("layer." + layer.abbreviation()) : layer.name();
    }
}
