package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * Compares the parts, use cases and interfaces of two model exports of an application. Types that only moved to
 * another package count as the same type, as in {@link ModelDiffService}.
 */
public final class ViewsDiffService {

    /**
     * Compares two exports.
     *
     * @param from  the older state
     * @param to    the newer state
     * @param moves names of moved types in the older state to their names in the newer one, e.g. from
     *              {@link ModelDiff#types()}
     * @return the differences
     */
    public ViewsDiff compare(final ExportedModel from, final ExportedModel to, final Map<String, String> moves) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        final UnaryOperator<String> rename = name -> moves == null ? name : moves.getOrDefault(name, name);
        return new ViewsDiff(changes(parts(from, rename), parts(to, UnaryOperator.identity())),
            changes(useCases(from, rename), useCases(to, UnaryOperator.identity())),
            changes(interfaces(from.edges(), rename), interfaces(to.edges(), UnaryOperator.identity())));
    }

    private static Map<String, Set<String>> parts(final ExportedModel model, final UnaryOperator<String> rename) {
        final Map<String, Set<String>> parts = new LinkedHashMap<>();
        for (final ExportedViews.Partition partition : model.views().partitions()) {
            final Set<String> members = new TreeSet<>();
            partition.uses().forEach(use -> members.add("part:" + use.upstream()));
            parts.put(partition.name(), members);
        }
        model.views().typeParts().forEach((type, part) -> {
            final Set<String> members = parts.get(part);
            if (members != null) {
                members.add("type:" + rename.apply(type));
            }
        });
        return parts;
    }

    private static Map<String, Set<String>> useCases(final ExportedModel model, final UnaryOperator<String> rename) {
        final Map<String, Set<String>> useCases = new LinkedHashMap<>();
        for (final ExportedViews.UseCase useCase : model.views().useCases()) {
            final Set<String> members = new TreeSet<>();
            useCase.participants().forEach(participant -> members.add("type:" + rename.apply(participant.type())));
            useCase.endpoints().forEach(endpoint -> members.add(endpoint.kind() + ":" + endpoint.name()));
            useCase.operations().forEach(operation -> members.add("operation:" + operation));
            useCases.put(rename.apply(useCase.entry()), members);
        }
        return useCases;
    }

    private static Map<String, Set<String>> interfaces(final ExportedEdges edges,
            final UnaryOperator<String> rename) {
        final Map<String, Set<String>> interfaces = new LinkedHashMap<>();
        if (edges != null) {
            edges.inbound().forEach(inbound -> inbound.apis().forEach(api -> add(interfaces, api, rename)));
            edges.outbound().forEach(outbound -> outbound.clients().forEach(client -> add(interfaces, client,
                rename)));
        }
        return interfaces;
    }

    private static void add(final Map<String, Set<String>> interfaces, final ExportedEdges.Interface api,
            final UnaryOperator<String> rename) {
        final Set<String> operations = interfaces.computeIfAbsent(rename.apply(api.type()), key -> new TreeSet<>());
        api.operations().forEach(operation -> operations.add("operation:" + operation.describe()));
    }

    private static List<ElementChange> changes(final Map<String, Set<String>> before,
            final Map<String, Set<String>> after) {
        final List<ElementChange> changes = new ArrayList<>();
        after.forEach((name, members) -> {
            final Set<String> old = before.get(name);
            if (old == null) {
                changes.add(new ElementChange(name, ElementChange.Kind.ADDED, List.copyOf(members), List.of()));
            } else if (!old.equals(members)) {
                changes.add(new ElementChange(name, ElementChange.Kind.CHANGED, minus(members, old),
                    minus(old, members)));
            }
        });
        before.forEach((name, members) -> {
            if (!after.containsKey(name)) {
                changes.add(new ElementChange(name, ElementChange.Kind.REMOVED, List.of(), List.copyOf(members)));
            }
        });
        return changes;
    }

    private static List<String> minus(final Set<String> set, final Set<String> other) {
        return set.stream().filter(member -> !other.contains(member)).toList();
    }
}
