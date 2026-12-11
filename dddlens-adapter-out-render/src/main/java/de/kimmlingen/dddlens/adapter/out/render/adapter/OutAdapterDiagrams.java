package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.EdgeKind;
import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.Node;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.AdapterType.TypeField;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.Collaborator;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityPart;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the diagrams of the outbound adapters: port, adapter, clients with the models of the partner interface,
 * repositories, persistence types with columns, key and collection tables, foreign keys of the schema and the
 * mappings of the mappers.
 */
final class OutAdapterDiagrams {

    private static final String TABLE_PREFIX = "table:";

    private final AdapterNodes nodes;

    private final AdapterModel adapters;

    private final Labels labels;

    private final ChannelNodes channels;

    /**
     * Texts of the diagram.
     *
     * @param manages    label of the edge from a repository to its persistence type
     * @param uses       label of the edge to a further persistence type
     * @param key        marker of a composite key
     * @param foreignKey marker of a foreign key column
     */
    record Labels(String manages, String uses, String key, String foreignKey) {
    }

    /**
     * Creates the builder without contract channels and with English labels of the channels.
     *
     * @param nodes    boxes of the types
     * @param adapters the adapter model
     * @param labels   texts
     */
    OutAdapterDiagrams(final AdapterNodes nodes, final AdapterModel adapters, final Labels labels) {
        this(nodes, adapters, labels, new ChannelNodes(java.util.Map.of(), title -> "contract channel: " + title,
            "sends", "receives"));
    }

    /**
     * Creates the builder.
     *
     * @param nodes    boxes of the types
     * @param adapters the adapter model
     * @param labels   texts
     * @param channels the boxes of the channels an adapter sends to
     */
    OutAdapterDiagrams(final AdapterNodes nodes, final AdapterModel adapters, final Labels labels,
            final ChannelNodes channels) {
        this.nodes = nodes;
        this.adapters = adapters;
        this.labels = labels;
        this.channels = channels;
    }

    /**
     * Builds the overview: ports and the adapters implementing them.
     *
     * @param outbound the adapters
     * @return the diagram
     */
    AdapterGraph overview(final List<OutboundAdapterInfo> outbound) {
        final AdapterGraph graph = new AdapterGraph();
        outbound.forEach(adapter -> addAdapterWithPorts(graph, adapter));
        return graph;
    }

    /**
     * Builds a detail diagram for a group of adapters.
     *
     * @param outbound the adapters of the group
     * @return the diagram
     */
    AdapterGraph detail(final List<OutboundAdapterInfo> outbound) {
        final AdapterGraph graph = new AdapterGraph();
        final List<TypeRef> adapterMappers = new ArrayList<>();
        for (final OutboundAdapterInfo adapter : outbound) {
            final String id = adapter.type().qualifiedName();
            addAdapterWithPorts(graph, adapter);
            channels.addSent(graph, id, adapters.sent().stream()
                .filter(channel -> channel.type().equals(adapter.type())).toList());
            final Set<TypeRef> viaRepository = new HashSet<>();
            for (final Collaborator collaborator : adapter.collaborators()) {
                switch (collaborator) {
                    case ClientUse client -> addClient(graph, id, client);
                    case RepositoryUse repository -> addRepository(graph, id, repository, viaRepository);
                    case MapperUse mapper -> adapterMappers.add(mapper.mapper());
                }
            }
            for (final TypeRef entity : adapter.entities()) {
                if (!viaRepository.contains(entity)) {
                    addEntity(graph, entity);
                    graph.connect(id, entity.qualifiedName(), EdgeKind.DEPENDENCY, labels.uses());
                }
            }
        }
        addForeignKeys(graph);
        for (final AdapterNodes.Mapping mapping : nodes.mappings(adapterMappers)) {
            final String source = mapping.source().qualifiedName();
            final String target = mapping.target().qualifiedName();
            if (!graph.has(source) && !graph.has(target)) {
                continue;
            }
            graph.add(graph.has(source) ? nodes.roleNode(mapping.target()) : nodes.roleNode(mapping.source()));
            graph.connect(source, target, EdgeKind.DEPENDENCY, "mapped by " + mapping.mapper());
        }
        return graph;
    }

    private void addAdapterWithPorts(final AdapterGraph graph, final OutboundAdapterInfo adapter) {
        // With generic ports only the adapter shows the concrete types; then show its methods.
        final List<String> methods = adapter.genericPort() ? nodes.operationLines(adapter.type()) : List.of();
        final String id = adapter.type().qualifiedName();
        graph.add(new Node(id, nodes.name(adapter.type()), "AD", "Adapter", List.of(), methods));
        for (final TypeRef port : adapter.ports()) {
            graph.add(nodes.roleNode(port));
            graph.connect(id, port.qualifiedName(), EdgeKind.IMPLEMENTS, null);
        }
    }

    private void addClient(final AdapterGraph graph, final String adapter, final ClientUse use) {
        final String client = use.client().qualifiedName();
        graph.add(new Node(client, nodes.name(use.client()), "RC", "RestClient", List.of(),
            AdapterNodes.lines(use.operations())));
        graph.connect(adapter, client, EdgeKind.ASSOCIATION, null);
        for (final ModelUse model : use.models()) {
            final boolean added = graph.add(nodes.modelNode(model.model()));
            graph.connect(client, model.model().qualifiedName(), EdgeKind.ASSOCIATION,
                model.direction() == Direction.INPUT ? "Request" : "Response");
            if (added) {
                addModelFields(graph, model.model());
            }
        }
    }

    private void addModelFields(final AdapterGraph graph, final TypeRef model) {
        final AdapterType known = nodes.type(model).orElse(null);
        if (known == null || known.enumType()) {
            return;
        }
        for (final TypeField field : known.fields()) {
            for (final TypeRef fieldType : field.ownTypes()) {
                if (nodes.partnerModel(fieldType) && !fieldType.equals(model)) {
                    final boolean added = graph.add(nodes.modelNode(fieldType));
                    graph.connect(model.qualifiedName(), fieldType.qualifiedName(), EdgeKind.COMPOSITION,
                        field.name());
                    if (added) {
                        addModelFields(graph, fieldType);
                    }
                }
            }
        }
    }

    private void addRepository(final AdapterGraph graph, final String adapter, final RepositoryUse use,
            final Set<TypeRef> viaRepository) {
        final String repository = use.repository().qualifiedName();
        graph.add(new Node(repository, nodes.name(use.repository()), "JR", "JpaRepository", List.of(),
            nodes.operationLines(use.repository())));
        graph.connect(adapter, repository, EdgeKind.ASSOCIATION, null);
        if (use.managedEntity() != null) {
            addEntity(graph, use.managedEntity());
            graph.connect(repository, use.managedEntity().qualifiedName(), EdgeKind.ASSOCIATION, labels.manages());
            viaRepository.add(use.managedEntity());
        }
        for (final TypeRef used : use.usedEntities()) {
            if (viaRepository.add(used)) {
                addEntity(graph, used);
                graph.connect(repository, used.qualifiedName(), EdgeKind.DEPENDENCY, labels.uses());
            }
        }
    }

    private void addEntity(final AdapterGraph graph, final TypeRef type) {
        final Optional<PersistenceEntity> known = adapters.entity(type);
        if (known.isEmpty()) {
            return;
        }
        final PersistenceEntity entity = known.get();
        final String id = type.qualifiedName();
        for (final EntityPart part : entity.parts()) {
            switch (part) {
                case EmbeddedKey key -> {
                    graph.add(new Node(key.type().qualifiedName(), key.simpleName(), "JK", "JpaKey",
                        key.columns().stream().map(this::memberLine).toList()));
                    graph.connect(id, key.type().qualifiedName(), EdgeKind.COMPOSITION, key.field());
                }
                case CollectionTable table -> {
                    final List<String> members = new ArrayList<>();
                    if (table.joinColumn() != null) {
                        members.add(table.joinColumn() + " (" + labels.foreignKey() + ")");
                    }
                    members.add(table.elementColumn() + ": " + table.elementType());
                    graph.add(new Node(TABLE_PREFIX + table.table(), table.table(), "TB", "CollectionTable",
                        members));
                    graph.connect(id, TABLE_PREFIX + table.table(), EdgeKind.COMPOSITION, table.field());
                }
            }
        }
        graph.add(new Node(id, entity.simpleName(), "JE", "JpaEntity",
            entity.members().stream().map(this::memberLine).toList()));
    }

    private String memberLine(final EntityMember member) {
        final String start = member.name() + ": " + member.type() + " (";
        return switch (member.kind()) {
            case EMBEDDED_KEY -> start + labels.key() + ")";
            case PRIMARY_KEY -> start + member.column() + ", PK)";
            case COLUMN, COLLECTION -> start + member.column() + ")";
        };
    }

    /**
     * Adds the foreign keys starting at a table in the diagram. The referenced table is added as persistence type if
     * there is one for it, otherwise as plain table.
     */
    private void addForeignKeys(final AdapterGraph graph) {
        final Map<String, String> tables = new HashMap<>();
        for (final Node node : graph.nodes()) {
            if (node.id().startsWith(TABLE_PREFIX)) {
                tables.put(node.name(), node.id());
            } else if ("JE".equals(node.classifier())) {
                final TypeRef type = TypeRef.of(node.id());
                if (adapters.analysedTypes().contains(type)) {
                    adapters.entity(type).ifPresent(entity -> tables.put(entity.table(), node.id()));
                }
            }
        }
        for (final ForeignKey key : adapters.foreignKeys()) {
            final String base = tables.get(key.baseTable());
            if (base == null) {
                continue;
            }
            String referenced = tables.get(key.referencedTable());
            if (referenced == null) {
                final Optional<PersistenceEntity> entity = adapters.tableOwner(key.referencedTable());
                if (entity.isPresent()) {
                    addEntity(graph, entity.get().type());
                    referenced = entity.get().type().qualifiedName();
                } else {
                    referenced = TABLE_PREFIX + key.referencedTable();
                    graph.add(new Node(referenced, key.referencedTable(), "TB", "Table", List.of()));
                }
            }
            if (!graph.connected(base, referenced, EdgeKind.COMPOSITION)) {
                graph.connect(base, referenced, EdgeKind.ASSOCIATION, "FK " + key.baseColumns());
            }
        }
    }
}
