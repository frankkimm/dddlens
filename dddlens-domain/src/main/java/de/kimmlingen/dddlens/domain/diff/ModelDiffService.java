package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Interface;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Compares two model exports of an application and names what changed in its architecture: types, roles and their
 * sources, placement, relations, the elements at the edges and the findings.
 *
 * <p>The comparison depends only on the content of the exports: not on their order, the language of the finding
 * messages or the dddlens version that wrote them. A type that changed only its package, with the same simple name,
 * kind and roles, counts as moved if the pair is unambiguous; its relations, edges and findings are compared under the
 * new name, so that the move does not appear a second time.</p>
 */
public final class ModelDiffService {

    private static final String PRIMARY_PORT = "PRIMARY_PORT";

    private static final String SECONDARY_PORT = "SECONDARY_PORT";

    /**
     * Compares two exports.
     *
     * @param from the older state
     * @param to   the newer state
     * @return the changes
     */
    public ModelDiff compare(final ExportedModel from, final ExportedModel to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        final Map<String, ExportedType> before = byName(from.types());
        final Map<String, ExportedType> after = byName(to.types());
        final Map<String, String> moves = moves(before, after);
        final UnaryOperator<String> rename = name -> name == null ? null : moves.getOrDefault(name, name);
        final GroupState placement = GroupState.of(from.placementKnown(), to.placementKnown());
        final GroupState edges = GroupState.of(from.edgesKnown(), to.edgesKnown());
        return new ModelDiff(StateInfo.of(from), StateInfo.of(to), from.application().basePackage(),
            to.application().basePackage(), types(before, after, moves, placement.comparable()),
            relations(from, to, rename), edges(from, to, rename, edges.comparable()), edges, placement,
            findings(from, to, rename));
    }

    private static Map<String, ExportedType> byName(final List<ExportedType> types) {
        final Map<String, ExportedType> result = new TreeMap<>();
        types.forEach(type -> result.put(type.name(), type));
        return result;
    }

    /**
     * Pairs removed and added types with the same simple name, kind and roles; only unambiguous pairs count.
     *
     * @return new name per old name
     */
    private static Map<String, String> moves(final Map<String, ExportedType> before,
            final Map<String, ExportedType> after) {
        final Map<String, List<ExportedType>> removed = bySimpleName(before, after);
        final Map<String, List<ExportedType>> added = bySimpleName(after, before);
        final Map<String, String> moves = new HashMap<>();
        removed.forEach((simpleName, candidates) -> {
            final List<ExportedType> counterparts = added.getOrDefault(simpleName, List.of());
            if (candidates.size() == 1 && counterparts.size() == 1) {
                final ExportedType old = candidates.getFirst();
                final ExportedType moved = counterparts.getFirst();
                if (old.kind().equals(moved.kind()) && old.rolePair().equals(moved.rolePair())) {
                    moves.put(old.name(), moved.name());
                }
            }
        });
        return moves;
    }

    private static Map<String, List<ExportedType>> bySimpleName(final Map<String, ExportedType> types,
            final Map<String, ExportedType> others) {
        final Map<String, List<ExportedType>> result = new TreeMap<>();
        types.values().stream().filter(type -> !others.containsKey(type.name()))
            .forEach(type -> result.computeIfAbsent(type.simpleName(), key -> new ArrayList<>()).add(type));
        return result;
    }

    private static List<TypeChange> types(final Map<String, ExportedType> before,
            final Map<String, ExportedType> after, final Map<String, String> moves, final boolean placement) {
        final Map<String, String> movedFrom = new HashMap<>();
        moves.forEach((old, moved) -> movedFrom.put(moved, old));
        final SortedMap<String, TypeChange> changes = new TreeMap<>();
        before.values().stream().filter(type -> !after.containsKey(type.name()) && !moves.containsKey(type.name()))
            .forEach(type -> changes.put(type.name(), new TypeChange(type.name(), null,
                new TreeSet<>(Set.of(ChangeKind.REMOVED)), TypeSnapshot.of(type), null)));
        for (final ExportedType type : after.values()) {
            final String previousName = movedFrom.get(type.name());
            final ExportedType previous = previousName != null ? before.get(previousName) : before.get(type.name());
            if (previous == null) {
                changes.put(type.name(), new TypeChange(type.name(), null, new TreeSet<>(Set.of(ChangeKind.ADDED)),
                    null, TypeSnapshot.of(type)));
                continue;
            }
            final Set<ChangeKind> kinds = changed(previous, type, placement);
            if (previousName != null) {
                kinds.add(ChangeKind.MOVED);
            }
            if (!kinds.isEmpty()) {
                changes.put(type.name(), new TypeChange(type.name(), previousName, new TreeSet<>(kinds),
                    TypeSnapshot.of(previous), TypeSnapshot.of(type)));
            }
        }
        return List.copyOf(changes.values());
    }

    private static Set<ChangeKind> changed(final ExportedType before, final ExportedType after,
            final boolean placement) {
        final Set<ChangeKind> kinds = EnumSet.noneOf(ChangeKind.class);
        final TypeSnapshot old = TypeSnapshot.of(before);
        final TypeSnapshot now = TypeSnapshot.of(after);
        if (!before.rolePair().equals(after.rolePair())) {
            kinds.add(ChangeKind.ROLE_CHANGED);
        } else {
            if (!old.details().equals(now.details())) {
                kinds.add(ChangeKind.DETAILS_CHANGED);
            }
            if (!old.sources().equals(now.sources())) {
                kinds.add(ChangeKind.ASSIGNMENT_CHANGED);
            }
        }
        if (placement && (!Objects.equals(old.layer(), now.layer()) || !Objects.equals(old.module(), now.module()))) {
            kinds.add(ChangeKind.PLACEMENT_CHANGED);
        }
        return kinds;
    }

    private static List<RelationChange> relations(final ExportedModel from, final ExportedModel to,
            final UnaryOperator<String> rename) {
        final Set<ExportedRelation> before = from.relations().stream()
            .map(relation -> relation.withEnds(rename.apply(relation.from()), rename.apply(relation.to())))
            .collect(Collectors.toCollection(TreeSet::new));
        final Set<ExportedRelation> after = new TreeSet<>(to.relations());
        final List<RelationChange> changes = new ArrayList<>();
        before.stream().filter(relation -> !after.contains(relation))
            .forEach(relation -> changes.add(new RelationChange(false, relation)));
        after.stream().filter(relation -> !before.contains(relation))
            .forEach(relation -> changes.add(new RelationChange(true, relation)));
        return changes;
    }

    private static List<EdgeChange> edges(final ExportedModel from, final ExportedModel to,
            final UnaryOperator<String> rename, final boolean section) {
        final Set<EdgeChange> before = elements(from, rename, section);
        final Set<EdgeChange> after = elements(to, UnaryOperator.identity(), section);
        final List<EdgeChange> changes = new ArrayList<>();
        before.stream().filter(element -> !after.contains(element))
            .forEach(element -> changes.add(element));
        after.stream().filter(element -> !before.contains(element))
            .forEach(element -> changes.add(new EdgeChange(element.category(), true, element.subject(),
                element.owner())));
        return changes;
    }

    /**
     * Collects the elements at the edges of one export as removed elements; the caller marks those of the newer
     * state as added.
     */
    private static Set<EdgeChange> elements(final ExportedModel model, final UnaryOperator<String> rename,
            final boolean section) {
        final Set<EdgeChange> result = new TreeSet<>();
        model.types().forEach(type -> {
            if (type.hasRole(PRIMARY_PORT)) {
                result.add(element(EdgeCategory.INBOUND_PORT, rename.apply(type.name()), null));
            }
            if (type.hasRole(SECONDARY_PORT)) {
                result.add(element(EdgeCategory.OUTBOUND_PORT, rename.apply(type.name()), null));
            }
        });
        if (!section) {
            return result;
        }
        final ExportedEdges edges = model.edgesOrEmpty();
        edges.inbound().forEach(adapter -> {
            result.add(element(EdgeCategory.INBOUND_ADAPTER, rename.apply(adapter.type()), null));
            adapter.apis().forEach(api -> addInterface(result, EdgeCategory.OFFERED_INTERFACE, api, rename));
        });
        edges.outbound().forEach(adapter -> {
            result.add(element(EdgeCategory.OUTBOUND_ADAPTER, rename.apply(adapter.type()), null));
            adapter.clients().forEach(client -> addInterface(result, EdgeCategory.USED_INTERFACE, client, rename));
        });
        edges.persistenceTypes().forEach(type -> {
            result.add(element(EdgeCategory.PERSISTENCE_TYPE, rename.apply(type.type()), null));
            if (type.table() != null) {
                result.add(element(EdgeCategory.TABLE, type.table(), null));
            }
        });
        edges.foreignKeys().forEach(key -> result.add(element(EdgeCategory.FOREIGN_KEY, key.describe(), null)));
        return result;
    }

    private static void addInterface(final Set<EdgeChange> result, final EdgeCategory category,
            final Interface api, final UnaryOperator<String> rename) {
        final String type = rename.apply(api.type());
        result.add(element(category, type, null));
        api.operations().forEach(operation -> result.add(element(EdgeCategory.OPERATION, operation.describe(),
            type)));
    }

    private static EdgeChange element(final EdgeCategory category, final String subject, final String owner) {
        return new EdgeChange(category, false, subject, owner);
    }

    private static List<FindingChange> findings(final ExportedModel from, final ExportedModel to,
            final UnaryOperator<String> rename) {
        final Map<ExportedFinding.Key, ExportedFinding> before = byKey(from.findings().stream()
            .map(finding -> finding.withType(rename.apply(finding.type()))).toList());
        final Map<ExportedFinding.Key, ExportedFinding> after = byKey(to.findings());
        final List<FindingChange> changes = new ArrayList<>();
        before.forEach((key, finding) -> {
            if (!after.containsKey(key)) {
                changes.add(new FindingChange(false, finding));
            }
        });
        after.forEach((key, finding) -> {
            if (!before.containsKey(key)) {
                changes.add(new FindingChange(true, finding));
            }
        });
        return changes;
    }

    private static Map<ExportedFinding.Key, ExportedFinding> byKey(final List<ExportedFinding> findings) {
        final Map<ExportedFinding.Key, ExportedFinding> result = new HashMap<>();
        findings.stream().sorted().forEach(finding -> result.putIfAbsent(finding.key(), finding));
        return result;
    }
}
