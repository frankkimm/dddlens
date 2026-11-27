package de.kimmlingen.dddlens.domain.history;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Computes the key figures of a model export, the same way for every state of the history.
 */
public final class MetricsCalculator {

    /** Relations that make a type a member of the aggregate of their source. */
    private static final Set<String> MEMBER_RELATIONS = Set.of("CONTAINS", "IDENTIFIED_BY");

    /** Ports in hexagonal and in DDD naming: repositories and outbound services are the ports of the domain. */
    private static final Set<String> PORTS = Set.of("PORT", "PRIMARY_PORT", "SECONDARY_PORT", "REPOSITORY",
        "OUTBOUND_SERVICE");

    private static final Set<String> ADAPTERS = Set.of("PRIMARY_ADAPTER", "SECONDARY_ADAPTER");

    /**
     * Computes the key figures.
     *
     * @param model the model export
     * @return its key figures
     */
    public Metrics calculate(final ExportedModel model) {
        Objects.requireNonNull(model, "model");
        final List<ExportedType> types = model.types();
        final int withoutRole = (int) types.stream().filter(type -> type.roles().isEmpty()).count();
        final Map<String, Integer> findings = model.findings().stream()
            .collect(Collectors.groupingBy(ExportedFinding::severity, TreeMap::new,
                Collectors.summingInt(finding -> 1)));
        final List<Integer> sizes = types.stream().filter(type -> has(type, Set.of("AGGREGATE_ROOT")))
            .map(root -> size(root.name(), model.relations())).toList();
        final int ports = (int) types.stream().filter(type -> has(type, PORTS)).count();
        final Set<String> adapters = new HashSet<>(types.stream().filter(type -> has(type, ADAPTERS))
            .map(ExportedType::name).toList());
        if (model.edges() != null) {
            // adapters dddlens finds in the code by their annotations and interfaces
            model.edges().inbound().forEach(inbound -> adapters.add(inbound.type()));
            model.edges().outbound().forEach(outbound -> adapters.add(outbound.type()));
        }
        return new Metrics(types.size(), withoutRole, new TreeMap<>(findings), sizes.size(),
            sizes.stream().mapToInt(Integer::intValue).max().orElse(0),
            sizes.stream().mapToInt(Integer::intValue).sum(), ports, adapters.size(), model.views().useCases().size(),
            interfaces(model.edges()));
    }

    private static boolean has(final ExportedType type, final Set<String> roles) {
        return type.roles().stream().anyMatch(role -> roles.contains(role.role()));
    }

    private static int size(final String root, final List<ExportedRelation> relations) {
        final Set<String> members = new LinkedHashSet<>(List.of(root));
        boolean grown = true;
        while (grown) {
            grown = false;
            for (final ExportedRelation relation : relations) {
                if (members.contains(relation.from()) && MEMBER_RELATIONS.contains(relation.kind())) {
                    grown |= members.add(relation.to());
                }
            }
        }
        return members.size();
    }

    private static int interfaces(final ExportedEdges edges) {
        if (edges == null) {
            return 0;
        }
        final Set<String> names = new HashSet<>();
        edges.inbound().forEach(inbound -> inbound.apis().forEach(api -> names.add(api.type())));
        edges.outbound().forEach(outbound -> outbound.clients().forEach(client -> names.add(client.type())));
        return names.size();
    }
}
