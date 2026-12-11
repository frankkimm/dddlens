package de.kimmlingen.dddlens.adapter.out.render.module;

import de.kimmlingen.dddlens.adapter.out.render.PictureCompletion;
import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModuleDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Draws the Maven modules in the own diagram model: one frame per layer from left to right in the order inbound
 * adapters, application, domain, outbound adapters, configuration, mixed or undetermined, not analysed; one box per
 * module with the layers of its types if mixed and the groups of its libraries; one arrow per dependency, those
 * against the direction dashed with the number of their finding.
 */
public class ModuleDiagramAdapter implements ModuleDiagramPort {

    private static final String FRAME = "AF";

    private static final List<ModuleLayer> ORDER = List.of(ModuleLayer.INBOUND_ADAPTER, ModuleLayer.APPLICATION,
        ModuleLayer.DOMAIN, ModuleLayer.OUTBOUND_ADAPTER, ModuleLayer.CONFIGURATION, ModuleLayer.MIXED,
        ModuleLayer.UNDETERMINED);

    private final PictureCompletion completion = new PictureCompletion();

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Diagram> render(final ArchitectureModel model, final RenderingEnvironment environment) {
        final ModuleFacts facts = model.modules();
        if (!facts.active()) {
            return Optional.empty();
        }
        final DddlensConfiguration configuration = environment.configuration();
        final DiagramNaming naming = DiagramNaming.of(configuration.output());
        final Labels labels = Labels.of(configuration.output().language());
        final DiagramSpec spec = new DiagramSpec(naming.id(DiagramKind.MODULES, ""), DiagramKind.MODULES,
            labels.get("diagram.modules"), List.of());
        final DisplayProfile display = configuration.toDisplaySettings().profileFor(spec);
        return Optional.of(completion.complete(spec.withDisplay(display), picture(facts, labels), environment,
            null));
    }

    /**
     * Builds the picture of the modules.
     *
     * @param facts  the modules
     * @param labels texts in the language of the output
     * @return the picture
     */
    static ClassDiagram picture(final ModuleFacts facts, final Labels labels) {
        final List<Item> items = new ArrayList<>();
        for (final ModuleLayer layer : ORDER) {
            final List<Item> boxes = facts.modules().stream().filter(ModuleInfo::analysed)
                .filter(module -> module.layer() == layer).map(ModuleDiagramAdapter::box).map(Item.class::cast)
                .toList();
            if (!boxes.isEmpty()) {
                items.add(new Frame("layer-" + layer.fileName(), labels.get("modules.layer." + layer.name()), FRAME,
                    "Layer", boxes));
            }
        }
        final List<Item> outside = facts.modules().stream().filter(module -> !module.analysed())
            .map(ModuleDiagramAdapter::box).map(Item.class::cast).toList();
        if (!outside.isEmpty()) {
            items.add(new Frame("layer-not-analysed", labels.get("modules.notAnalysed"), FRAME, "Layer", outside));
        }
        for (final ModuleDependency dependency : facts.dependencies()) {
            final String finding = switch (dependency.assessment()) {
                case OUTWARD -> "DDDLENS-126";
                case ADAPTERS_COUPLED -> "DDDLENS-127";
                default -> null;
            };
            items.add(new Edge(id(dependency.from()), id(dependency.to()), finding == null ? Edge.Kind.CALLS
                : Edge.Kind.DEPENDS, finding, null));
        }
        return new ClassDiagram(ClassDiagram.Family.MODULES, Layout.DOWN, items);
    }

    private static Box box(final ModuleInfo module) {
        final List<String> shares = module.layer() == ModuleLayer.MIXED ? module.shares().stream()
            .map(share -> share.layer().name() + " " + share.percent() + " %").toList() : List.of();
        final List<String> libraries = module.external().stream().map(ExternalDependency::group)
            .filter(LibraryGroup::blockedInDomain).distinct().sorted().map(LibraryGroup::name).toList();
        return new Box(id(module.name()), module.name(), style(module), "Module", List.of(shares, libraries), null,
            null);
    }

    private static String style(final ModuleInfo module) {
        if (!module.analysed() || module.layer() == null) {
            return "ND";
        }
        return switch (module.layer()) {
            case DOMAIN -> "AR";
            case APPLICATION -> "AS";
            case INBOUND_ADAPTER -> "PA";
            case OUTBOUND_ADAPTER -> "SA";
            default -> "ND";
        };
    }

    private static String id(final String module) {
        return "module-" + module.toLowerCase(Locale.ROOT);
    }
}
