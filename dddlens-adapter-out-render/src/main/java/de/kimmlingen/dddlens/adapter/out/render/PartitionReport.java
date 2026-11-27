package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.context.ConceptualDependency;
import de.kimmlingen.dddlens.domain.context.ForeignConcept;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.context.UsageEvidence;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Sections of the assignment report about the parts of an application: per part its aggregates, use cases and the
 * parts it uses with the first uses as evidence, and the concepts of other systems with the types using them.
 */
final class PartitionReport {

    /** Number of uses shown per relationship; the report names the total. */
    static final int EVIDENCE_SHOWN = 10;

    private PartitionReport() {
    }

    /**
     * Appends one section per part.
     *
     * @param model  the model
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void render(final ArchitectureModel model, final Labels labels, final List<String> out) {
        final Partitioning partitioning = model.partitioning();
        final String kind = partitioning.assignments().kind().fileName();
        out.add("## " + labels.get("report.parts." + kind));
        out.add("");
        for (final Partition partition : partitioning.assignments().partitions()) {
            out.add("### " + partition.name() + (partition.common() ? " (" + labels.get("report.common." + kind)
                + ")" : ""));
            out.add("");
            if (partition.description() != null) {
                out.add(partition.description());
                out.add("");
            }
            final List<TypeRef> types = partitioning.assignments().typesOf(partition.name());
            out.add("- " + labels.get("report.aggregates") + ": " + names(types.stream()
                .filter(type -> model.rolesOf(type).has(Role.AGGREGATE_ROOT)).toList()));
            out.add("- " + labels.get("report.useCases") + ": " + names(types.stream()
                .filter(type -> model.rolesOf(type).has(Role.APPLICATION_SERVICE)
                    || model.rolesOf(type).has(Role.PRIMARY_PORT)).toList()));
            out.add("- " + labels.get("report.typeCount", types.size()));
            for (final InternalPartitionRelation relation : partitioning.relations()) {
                if (relation.downstream().equals(partition.name())) {
                    out.add("- " + labels.get("report.uses", relation.upstream()) + (relation.kind() == null ? ""
                        : " (" + relation.kind().label() + (relation.declared() ? ", " + labels.get("report.declared")
                            : "") + ")") + ": " + evidence(relation, labels));
                }
            }
            out.add("");
        }
    }

    /**
     * Appends the section about concepts of other systems.
     *
     * @param model  the model
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void renderConcepts(final ArchitectureModel model, final Labels labels, final List<String> out) {
        final Partitioning partitioning = model.partitioning();
        out.add("## " + labels.get("report.foreignConcepts"));
        out.add("");
        out.add("| " + labels.get("report.owner") + " | " + labels.get("report.concepts") + " | "
            + labels.get("report.part." + partitioning.assignments().kind().fileName()) + " | "
            + labels.get("report.usedBy") + " |");
        out.add("|---|---|---|---|");
        for (final ForeignConcept concept : partitioning.concepts()) {
            final List<ConceptualDependency> uses = partitioning.dependencies().stream()
                .filter(dependency -> dependency.owner().equals(concept.owner())).toList();
            if (uses.isEmpty()) {
                out.add("| " + concept.owner() + " | " + names(List.copyOf(concept.types())) + " | – | – |");
            }
            for (final ConceptualDependency use : uses) {
                out.add("| " + concept.owner() + " | " + names(List.copyOf(use.concepts())) + " | "
                    + (use.partition() == null ? "–" : use.partition()) + " | " + shortened(List.copyOf(use.usedBy()),
                        labels) + " |");
            }
        }
        out.add("");
    }

    private static String evidence(final InternalPartitionRelation relation, final Labels labels) {
        if (relation.declaredOnly()) {
            return labels.get("report.notBacked");
        }
        final List<String> shown = relation.evidence().stream().limit(EVIDENCE_SHOWN).map(PartitionReport::pair)
            .toList();
        final int more = relation.evidence().size() - shown.size();
        return String.join(", ", shown) + (more > 0 ? " " + labels.get("report.more", more) : "");
    }

    private static String pair(final UsageEvidence evidence) {
        return "`" + evidence.from().simpleName() + "` → `" + evidence.to().simpleName() + "`";
    }

    private static String shortened(final List<TypeRef> types, final Labels labels) {
        final String shown = names(types.stream().limit(EVIDENCE_SHOWN).toList());
        final int more = types.size() - Math.min(types.size(), EVIDENCE_SHOWN);
        return shown + (more > 0 ? " " + labels.get("report.more", more) : "");
    }

    private static String names(final List<TypeRef> types) {
        return types.isEmpty() ? "–" : types.stream().map(type -> "`" + type.simpleName() + "`")
            .collect(Collectors.joining(", "));
    }
}
