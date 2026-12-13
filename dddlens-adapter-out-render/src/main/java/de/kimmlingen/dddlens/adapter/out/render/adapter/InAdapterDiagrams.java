package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.EdgeKind;
import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.Node;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.AdapterType.TypeField;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.SignatureType;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;

/**
 * Builds the diagrams of the inbound adapters: adapter, offered interface, the application services it calls, the
 * API models of its methods and the mappings of its mappers.
 */
final class InAdapterDiagrams {

    private final AdapterNodes nodes;

    private final String providesLabel;

    private final ChannelNodes channels;

    private final ProcessFacts processes;

    private final String performsLabel;

    /**
     * Creates the builder without contract channels and with English labels of the channels.
     *
     * @param nodes         boxes of the types
     * @param providesLabel label of the edge from a service to its result type
     */
    InAdapterDiagrams(final AdapterNodes nodes, final String providesLabel) {
        this(nodes, providesLabel, new ChannelNodes(java.util.Map.of(), title -> "contract channel: " + title, "sends",
            "receives"));
    }

    /**
     * Creates the builder.
     *
     * @param nodes         boxes of the types
     * @param providesLabel label of the edge from a service to its result type
     * @param channels      the boxes of the channels a listener receives from
     */
    InAdapterDiagrams(final AdapterNodes nodes, final String providesLabel, final ChannelNodes channels) {
        this(nodes, providesLabel, channels, ProcessFacts.NONE, "performs");
    }

    /**
     * Creates the builder with the steps of processes the adapters perform.
     *
     * @param nodes          boxes of the types
     * @param providesLabel  label of the edge from a service to its result type
     * @param channels       the boxes of the channels a listener receives from
     * @param processes      the processes whose steps the adapters perform; {@code null} for none
     * @param performsLabel  label of the edge from a step to its performer
     */
    InAdapterDiagrams(final AdapterNodes nodes, final String providesLabel, final ChannelNodes channels,
            final ProcessFacts processes, final String performsLabel) {
        this.processes = processes == null ? ProcessFacts.NONE : processes;
        this.performsLabel = performsLabel;
        this.channels = channels;
        this.nodes = nodes;
        this.providesLabel = providesLabel;
    }

    /**
     * Builds the overview: adapters, their interfaces and the services they call.
     *
     * @param adapters the adapters
     * @return the diagram
     */
    AdapterGraph overview(final List<InboundAdapterInfo> adapters) {
        final AdapterGraph graph = new AdapterGraph();
        for (final InboundAdapterInfo adapter : adapters) {
            addAdapterWithApis(graph, adapter);
            for (final ServiceCall call : adapter.services()) {
                addService(graph, adapter, call);
            }
        }
        return graph;
    }

    /**
     * Builds the detail diagram of one adapter.
     *
     * @param adapter the adapter
     * @return the diagram
     */
    AdapterGraph detail(final InboundAdapterInfo adapter) {
        final AdapterGraph graph = new AdapterGraph();
        final String id = adapter.type().qualifiedName();
        addAdapterWithApis(graph, adapter);
        channels.addReceived(graph, id, adapter.received());
        addSteps(graph, id, adapter.type());
        for (final ServiceCall call : adapter.services()) {
            addService(graph, adapter, call);
            addServiceSignature(graph, call);
        }
        for (final TypeRef model : adapter.requestModels()) {
            graph.add(nodes.modelNode(model));
            graph.connect(id, model.qualifiedName(), EdgeKind.ASSOCIATION, "Request");
        }
        final List<AdapterNodes.Mapping> mappings = nodes.mappings(adapter.mappers());
        boolean changed = true;
        while (changed) {
            changed = addModelFields(graph) | addMappings(graph, mappings);
        }
        return graph;
    }

    private void addAdapterWithApis(final AdapterGraph graph, final InboundAdapterInfo adapter) {
        // Adapters marked as primary adapter keep that stereotype; others are shown as controllers.
        final boolean marked = nodes.roles(adapter.type()).has(Role.PRIMARY_ADAPTER);
        final String id = adapter.type().qualifiedName();
        graph.add(new Node(id, nodes.name(adapter.type()), marked ? "PA" : "CT",
            marked ? "PrimaryAdapter" : "Controller", List.of(), nodes.operationLines(adapter.type())));
        for (final TypeRef api : adapter.apis()) {
            // An interface missing on the class path is shown without methods.
            graph.add(new Node(api.qualifiedName(), AdapterNodes.lastSegment(api), "API", "Api", List.of(),
                nodes.operationLines(api)));
            graph.connect(id, api.qualifiedName(), EdgeKind.IMPLEMENTS, null);
        }
    }

    /** The steps of processes the adapter performs, each a box leading to the adapter. */
    private void addSteps(final AdapterGraph graph, final String id, final TypeRef adapter) {
        processes.performedBy(adapter).stream().map(binding -> binding.process() + "#" + binding.element())
            .distinct().forEach(step -> {
                final String key = step.substring(0, step.indexOf('#'));
                final String element = step.substring(step.indexOf('#') + 1);
                final String node = "step:" + step;
                graph.add(new Node(node, processes.label(key, element), "PS", "ProcessStep",
                    List.of(processes.entry(key).map(entry -> entry.process().label()).orElse(key)), List.of()));
                graph.connect(node, id, EdgeKind.ASSOCIATION, performsLabel);
            });
    }

    private void addService(final AdapterGraph graph, final InboundAdapterInfo adapter, final ServiceCall call) {
        graph.add(nodes.roleNode(call.service()));
        graph.connect(adapter.type().qualifiedName(), call.service().qualifiedName(), EdgeKind.ASSOCIATION, null);
    }

    private void addServiceSignature(final AdapterGraph graph, final ServiceCall call) {
        final String service = call.service().qualifiedName();
        for (final SignatureType type : call.signature()) {
            graph.add(nodes.roleNode(type.type()));
            if (type.direction() == Direction.INPUT) {
                graph.connect(type.type().qualifiedName(), service, EdgeKind.DEPENDENCY, "<<is processed by>>");
            } else {
                graph.connect(service, type.type().qualifiedName(), EdgeKind.DEPENDENCY, providesLabel);
            }
        }
    }

    private boolean addModelFields(final AdapterGraph graph) {
        boolean changed = false;
        for (final Node node : graph.nodes()) {
            if (!"AM".equals(node.classifier())) {
                continue;
            }
            final TypeRef model = TypeRef.of(node.id());
            final AdapterType known = nodes.type(model).orElse(null);
            if (known == null || !known.analysed() || known.enumType()) {
                continue;
            }
            for (final TypeField field : known.fields()) {
                for (final TypeRef fieldType : field.ownTypes()) {
                    if (nodes.apiModel(fieldType) && !fieldType.equals(model)) {
                        changed |= graph.add(nodes.modelNode(fieldType));
                        graph.connect(node.id(), fieldType.qualifiedName(), EdgeKind.COMPOSITION, field.name());
                    }
                }
            }
        }
        return changed;
    }

    private boolean addMappings(final AdapterGraph graph, final List<AdapterNodes.Mapping> mappings) {
        boolean changed = false;
        for (final AdapterNodes.Mapping mapping : mappings) {
            final String source = mapping.source().qualifiedName();
            final String target = mapping.target().qualifiedName();
            boolean hasSource = graph.has(source);
            boolean hasTarget = graph.has(target);
            if (hasSource && !hasTarget && nodes.apiModel(mapping.target())) {
                changed |= graph.add(nodes.modelNode(mapping.target()));
                hasTarget = true;
            } else if (hasTarget && !hasSource && nodes.apiModel(mapping.source())) {
                changed |= graph.add(nodes.modelNode(mapping.source()));
                hasSource = true;
            }
            if (hasSource && hasTarget) {
                graph.connect(source, target, EdgeKind.DEPENDENCY, "mapped by " + mapping.mapper());
            }
        }
        return changed;
    }
}
