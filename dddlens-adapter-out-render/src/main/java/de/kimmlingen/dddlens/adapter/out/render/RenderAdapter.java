package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.DomainDiagramBuilder;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramRenderPort;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramContent;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramScope;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Own renderers of dddlens: diagrams rendered directly from the model, and the completion of every diagram with the
 * abbreviations of layer and module, the legend, the footer with the versions and the PlantUML conversion. The display
 * options of every diagram come from its specification.
 */
public class RenderAdapter implements DiagramRenderPort {

    private final DomainDiagramBuilder domainBuilder = new DomainDiagramBuilder();

    private final PictureCompletion completion = new PictureCompletion();

    private final DiagramContent content = new DiagramContent();

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Diagram> render(final ArchitectureModel model, final List<DiagramSpec> specs,
            final RenderingEnvironment environment) {
        final List<Diagram> diagrams = new java.util.ArrayList<>();
        final Labels labels = Labels.of(environment.configuration().output().language());
        final DomainDiagramBuilder.EdgeTexts texts = new DomainDiagramBuilder.EdgeTexts(labels.get("edge.readsFrom"),
            labels.get("edge.writesTo"), labels.get("edge.projectedFrom"));
        for (final DiagramSpec spec : specs) {
            final DisplayProfile display = spec.display();
            final DomainDiagramBuilder.Options options = new DomainDiagramBuilder.Options(display.aggregatesLeft(),
                display.fields(), display.methods(), labels.get("puml.layoutHint"));
            final DiagramScope scope = switch (spec.kind()) {
                case DOMAIN_OVERVIEW -> content.forOverview(model);
                case DOMAIN_AGGREGATE, DOMAIN_TOPIC -> content.forFocus(model, spec.focus(), spec.flowsFrom());
                case DOMAIN_PARTITION -> content.forPart(model, spec.focus());
                default -> null;
            };
            if (spec.kind() == DiagramKind.DOMAIN_AREAS) {
                // the areas a use case leads to, those with a diagram of their own
                final Set<TypeRef> roots = new HashSet<>();
                content.pictureFrames(model).keySet().stream()
                    .filter(root -> content.hasUseCase(model, content.forArea(model, root))).forEach(roots::add);
                diagrams.add(completion.complete(spec, domainBuilder.areas(model, options, roots), environment,
                    null));
            } else if (spec.kind() == DiagramKind.DOMAIN_MODEL) {
                diagrams.add(completion.complete(spec, domainBuilder.picture(model, options), environment, null));
            } else if (spec.kind() == DiagramKind.DOMAIN_AREA) {
                diagrams.add(completion.complete(spec, domainBuilder.picture(model, options,
                    content.forArea(model, spec.focus().getFirst()).included()), environment, null));
            } else if (scope != null) {
                diagrams.add(completion.complete(spec, domainBuilder.domain(model, scope, options, texts),
                    environment, homePart(spec, environment)));
            }
        }
        return diagrams;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Diagram complete(final Diagram diagram, final RenderingEnvironment environment) {
        if (!diagram.plantUml().isEmpty() && diagram.sequence() == null) {
            // Written from the class diagram model, completed already.
            return diagram;
        }
        final DisplayProfile display = diagram.spec().display();
        final Labels labels = Labels.of(environment.configuration().output().language());
        final String title = environment.configuration().output().titleOf(diagram.spec().title());
        final String footer = environment.provenance().footer(display.versions().showsProject(),
            display.versions().showsDddlens());
        if (diagram.sequence() != null && diagram.plantUml().isEmpty()) {
            final OriginDisplay origin = display.origin();
            return diagram.withPlantUml(SequencePlantUml.write(diagram.sequence(), title, new SequencePlantUml.Style(
                display.legend() ? labels.get("legend") : null, labels.get("legend.roles"),
                labels.get("legend.layers"), labels.get("legend.modules"), display.legendLayout(),
                environment.placements(), origin.showsLayer(), origin.showsModule(),
                layer -> layerName(layer, labels), footer)));
        }
        return diagram;
    }

    /**
     * Returns the part a diagram of one part belongs to: the part of its focus types, which are exactly the types
     * assigned to it.
     */
    private static PartRef homePart(final DiagramSpec spec, final RenderingEnvironment environment) {
        if (spec.kind() != DiagramKind.DOMAIN_PARTITION) {
            return null;
        }
        return spec.focus().stream().map(type -> environment.placements().get(type))
            .filter(placement -> placement != null && placement.part() != null)
            .map(TypePlacement::part).findFirst().orElse(null);
    }

    private static String layerName(final Layer layer, final Labels labels) {
        return layer.isDefault() ? labels.get("layer." + layer.abbreviation()) : layer.name();
    }
}
