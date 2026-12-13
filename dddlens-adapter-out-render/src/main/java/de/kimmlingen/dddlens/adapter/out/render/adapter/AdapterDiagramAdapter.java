package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.PictureCompletion;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.AdapterDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.DataAccessDerivation;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Renders the adapter diagrams from the adapters of the architecture model: overviews of inbound and outbound
 * adapters, one diagram per inbound adapter and one per configured group of outbound adapters.
 */
public class AdapterDiagramAdapter implements AdapterDiagramPort {

    private static final DataAccessDerivation GROUPS = new DataAccessDerivation();

    private final AdapterDiagramBuilder builder = new AdapterDiagramBuilder();

    private final PictureCompletion completion = new PictureCompletion();

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Diagram> render(final ArchitectureModel model, final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        final DddlensConfiguration.AdaptersConfig config = configuration.adapters();
        final DiagramNaming naming = DiagramNaming.of(configuration.output());
        final Labels labels = Labels.of(configuration.output().language());
        final AdapterModel adapters = model.adapters();
        final Set<TypeRef> known = adapters.analysedTypes();
        final AdapterNodes nodes = new AdapterNodes(model);
        final List<Diagram> diagrams = new ArrayList<>();
        final ChannelNodes channels = new ChannelNodes(environment.contractChannels(),
            title -> labels.get("channel.contract", title), labels.get("edge.sends"), labels.get("edge.receives"));
        if (config.inPackage() != null) {
            final InAdapterDiagrams in = new InAdapterDiagrams(nodes, labels.get("edge.provides"), channels,
                model.processes(), labels.get("edge.performs"));
            final List<InboundAdapterInfo> inbound = adapters.inbound();
            diagrams.add(diagram(naming, labels, DiagramKind.ADAPTER_IN_OVERVIEW, null, List.of(),
                in.overview(inbound), environment, known, model));
            final Map<String, Long> simpleNames = inbound.stream()
                .collect(Collectors.groupingBy(adapter -> nodes.name(adapter.type()), Collectors.counting()));
            for (final InboundAdapterInfo adapter : inbound) {
                diagrams.add(diagram(naming, labels, DiagramKind.ADAPTER_IN_DETAIL,
                    adapterName(adapter.type(), nodes, simpleNames), List.of(adapter.type()), in.detail(adapter),
                    environment, known, model));
            }
        }
        if (config.outPackage() != null && config.portPackage() != null) {
            final OutAdapterDiagrams out = new OutAdapterDiagrams(nodes, adapters,
                new OutAdapterDiagrams.Labels(labels.get("edge.manages"), labels.get("edge.uses"),
                    labels.get("column.key"), labels.get("column.foreignKey")), channels);
            final List<OutboundAdapterInfo> outbound = adapters.outbound();
            diagrams.add(diagram(naming, labels, DiagramKind.ADAPTER_OUT_OVERVIEW, null, List.of(),
                out.overview(outbound), environment, known, model));
            final Map<String, OutboundAdapterInfo> byName = new HashMap<>();
            outbound.forEach(adapter -> byName.put(adapter.type().qualifiedName(), adapter));
            final Set<String> assigned = new LinkedHashSet<>();
            final Map<String, List<TypeRef>> declared = new LinkedHashMap<>();
            // a class name places its adapter, a package pattern the adapters below it that no name places and no
            // earlier group took
            final Set<String> named = new java.util.HashSet<>();
            config.groups().values().forEach(names -> names.stream().filter(name -> !name.endsWith(".."))
                .forEach(name -> named.add(configuration.resolveType(name, known).qualifiedName())));
            final Set<String> taken = new java.util.HashSet<>();
            config.groups().forEach((group, names) -> declared.put(group, names.stream()
                .flatMap(name -> configuration.resolveTypes(name, known).stream()
                    .filter(type -> !name.endsWith("..") || !named.contains(type.qualifiedName())))
                .filter(type -> byName.containsKey(type.qualifiedName()) && taken.add(type.qualifiedName()))
                .toList()));
            // the adapters the file does not group go to the group of their aggregate (convention adapterGroups)
            final Map<String, List<TypeRef>> groups = configuration.conventions().holds(Convention.ADAPTER_GROUPS)
                ? GROUPS.adapterGroups(model, declared) : declared;
            groups.forEach((group, types) -> {
                final List<OutboundAdapterInfo> members = new ArrayList<>();
                for (final TypeRef type : types) {
                    members.add(byName.get(type.qualifiedName()));
                    assigned.add(type.qualifiedName());
                }
                diagrams.add(diagram(naming, labels, DiagramKind.ADAPTER_OUT_DETAIL, group, types(members),
                    out.detail(members), environment, known, model));
            });
            final List<OutboundAdapterInfo> others = outbound.stream()
                .filter(adapter -> !assigned.contains(adapter.type().qualifiedName())).toList();
            if (!others.isEmpty()) {
                diagrams.add(diagram(naming, labels, DiagramKind.ADAPTER_OUT_DETAIL,
                    labels.get("adapter.otherGroup"), types(others), out.detail(others), environment, known, model));
            }
        }
        return diagrams;
    }

    private static List<TypeRef> types(final List<OutboundAdapterInfo> adapters) {
        return adapters.stream().map(OutboundAdapterInfo::type).toList();
    }

    /**
     * Completes a diagram of adapters; its focus names the adapters it shows in detail, so that the export and the
     * views know which adapters it belongs to.
     */
    private Diagram diagram(final DiagramNaming naming, final Labels labels, final DiagramKind kind,
            final String name, final List<TypeRef> focus, final AdapterGraph graph,
            final RenderingEnvironment environment, final Set<TypeRef> known, final ArchitectureModel model) {
        final DddlensConfiguration configuration = environment.configuration();
        connectAggregateData(graph, configuration, labels, known, model);
        final boolean inbound = kind == DiagramKind.ADAPTER_IN_OVERVIEW || kind == DiagramKind.ADAPTER_IN_DETAIL;
        final String shown = name == null ? labels.get("diagram.adapterOverview") : name.replace('-', ' ');
        final String title = labels.get(inbound ? "diagram.adapterIn" : "diagram.adapterOut", shown);
        final DiagramSpec spec = new DiagramSpec(naming.id(kind, name), kind, title, focus);
        // The options of the diagram decide which members the boxes show, which legend and abbreviations it gets.
        final DisplayProfile display = configuration.toDisplaySettings().profileFor(spec);
        return completion.complete(spec.withDisplay(display), builder.build(graph, display.fields(),
            display.methods()), environment, null);
    }

    /**
     * Connects types of the diagram with the aggregates they are projected from, read from or written to, as the
     * configuration tells, then, for the types the configuration says nothing about, as the model derived it
     * (convention {@code dataAccess}).
     */
    private static void connectAggregateData(final AdapterGraph graph, final DddlensConfiguration configuration,
            final Labels labels, final Set<TypeRef> known, final ArchitectureModel model) {
        final Set<String> declared = new HashSet<>();
        for (final DddlensConfiguration.ClassConfig entry : configuration.classes()) {
            final String source = configuration.resolveType(entry.className(), known).qualifiedName();
            if (!entry.projectionOf().isEmpty() || !entry.readsFrom().isEmpty() || !entry.writesTo().isEmpty()) {
                declared.add(source);
            }
            if (graph.has(source)) {
                connect(graph, source, entry.projectionOf(), labels.get("edge.projectedFrom"), configuration, known);
                connect(graph, source, entry.readsFrom(), labels.get("edge.readsFrom"), configuration, known);
                connect(graph, source, entry.writesTo(), labels.get("edge.writesTo"), configuration, known);
            }
        }
        final Map<RelationKind, String> texts = Map.of(RelationKind.PROJECTED_FROM, labels.get("edge.projectedFrom"),
            RelationKind.READS_FROM, labels.get("edge.readsFrom"), RelationKind.WRITES_TO, labels.get("edge.writesTo"));
        for (final Relation relation : model.relationsOf(texts.keySet())) {
            final String source = relation.from().qualifiedName();
            final String target = relation.to().qualifiedName();
            // adapters inherit the links of their ports; the diagram draws them at the port only
            if (!declared.contains(source) && graph.has(source) && graph.has(target)
                && !model.rolesOf(relation.from()).has(Role.SECONDARY_ADAPTER)) {
                graph.connect(source, target, AdapterGraph.EdgeKind.DEPENDENCY, texts.get(relation.kind()));
            }
        }
    }

    private static void connect(final AdapterGraph graph, final String source, final Collection<String> aggregates,
            final String label, final DddlensConfiguration configuration, final Set<TypeRef> known) {
        aggregates.stream().map(name -> configuration.resolveType(name, known).qualifiedName()).filter(graph::has)
            .forEach(aggregate -> graph.connect(source, aggregate, AdapterGraph.EdgeKind.DEPENDENCY, label));
    }

    /**
     * Returns the name of an adapter in file names: the simple name, prefixed by the last package segment if several
     * adapters share the simple name.
     */
    private static String adapterName(final TypeRef adapter, final AdapterNodes nodes,
            final Map<String, Long> simpleNames) {
        final String simpleName = nodes.name(adapter);
        if (simpleNames.get(simpleName) == 1) {
            return simpleName;
        }
        final String packageName = packageName(adapter);
        return packageName.substring(packageName.lastIndexOf('.') + 1) + "-" + simpleName;
    }

    private static String packageName(final TypeRef type) {
        final int dot = type.qualifiedName().lastIndexOf('.');
        return dot < 0 ? "" : type.qualifiedName().substring(0, dot);
    }
}
