package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.diagram.DiagramContent;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Selects the diagrams to render from the model and the configuration. Models with at least one aggregate get domain
 * diagrams (overview, one per aggregate, one per topic); models without aggregates get one domain picture under the
 * name of the overview.
 */
public class DiagramSelectionService {

    /** Roles whose types are flow targets of the diagram of one part. */
    private static final List<Role> FOCUS_ROLES = List.of(Role.AGGREGATE_ROOT, Role.APPLICATION_SERVICE,
        Role.DOMAIN_SERVICE, Role.REPOSITORY, Role.OUTBOUND_SERVICE, Role.READ_MODEL, Role.QUERY_HANDLER,
        Role.APPLICATION_MODEL);

    /**
     * Selects the diagrams.
     *
     * @param model         the model
     * @param configuration the configuration
     * @return diagram specifications in rendering order, each with the display options in effect for it
     */
    public List<DiagramSpec> select(final ArchitectureModel model, final DddlensConfiguration configuration) {
        final DisplaySettings display = configuration.toDisplaySettings();
        return specs(model, configuration).stream().map(spec -> spec.withDisplay(display.profileFor(spec)))
            .toList();
    }

    private List<DiagramSpec> specs(final ArchitectureModel model, final DddlensConfiguration configuration) {
        final DiagramNaming naming = DiagramNaming.of(configuration.output());
        final Labels labels = Labels.of(configuration.output().language());
        final DddlensConfiguration.DiagramsConfig diagrams = configuration.diagrams();
        final List<DiagramSpec> specs = new ArrayList<>();
        if (model.roles().isEmpty()) {
            return specs;
        }
        if (!model.hasDomainLayer()) {
            // Without aggregates one domain picture from the role model replaces the diagrams of DomainLifeCycles; with
            // many areas an overview of the areas takes its place and the whole picture becomes an additional file.
            final int areas = new DiagramContent().pictureFrames(model).size();
            final boolean large = diagrams.areaOverviewFrom() > 0 && areas >= diagrams.areaOverviewFrom();
            if (large) {
                specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_AREAS, null), DiagramKind.DOMAIN_AREAS,
                    labels.get("diagram.areas"), List.of()));
            }
            specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_MODEL, large ? "full" : null),
                DiagramKind.DOMAIN_MODEL, labels.get("diagram.model"), List.of()));
            if (diagrams.perArea()) {
                // One diagram per area of the picture, a section of it from the commands and use cases to the frame;
                // areas no use case leads to, e.g. lone enums or models, get none.
                final DiagramContent content = new DiagramContent();
                content.pictureFrames(model).keySet().stream()
                    .filter(root -> content.hasUseCase(model, content.forArea(model, root)))
                    .sorted(Comparator.comparing(TypeRef::simpleName).thenComparing(TypeRef::qualifiedName))
                    .forEach(root -> specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_AREA,
                        frameName(root, model)), DiagramKind.DOMAIN_AREA, labels.get("diagram.partition.area",
                            root.simpleName()), List.of(root))));
            }
            return specs;
        }
        if (diagrams.overview()) {
            specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_OVERVIEW, null), DiagramKind.DOMAIN_OVERVIEW,
                labels.get("diagram.overview"), List.of()));
        }
        if (diagrams.perAggregate()) {
            final List<TypeRef> excluded = resolve(diagrams.excludeAggregates(), configuration, model);
            for (final TypeRef aggregate : model.aggregates()) {
                if (excluded.contains(aggregate)) {
                    continue;
                }
                final List<TypeRef> focus = new ArrayList<>();
                focus.add(aggregate);
                focus.addAll(aggregateFlows(aggregate, configuration, model));
                final String name = aggregate.simpleName();
                specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_AGGREGATE, name),
                    DiagramKind.DOMAIN_AGGREGATE, labels.get("diagram.aggregate", name), focus,
                    flowsOf(aggregate, diagrams.aggregateFlowsFrom(), configuration, model)));
            }
        }
        diagrams.topics().forEach((name, flows) -> specs.add(new DiagramSpec(
            naming.id(DiagramKind.DOMAIN_TOPIC, name), DiagramKind.DOMAIN_TOPIC,
            labels.get("diagram.topic", name.replace('-', ' ')),
            resolve(flows, configuration, model),
            resolve(diagrams.topicFlowsFrom().getOrDefault(name, List.of()), configuration, model))));
        specs.addAll(partitions(model, configuration, naming, labels));
        return specs;
    }

    /**
     * One diagram per declared part: all types assigned to the part as focus, so that the diagram shows the part as
     * assigned (aggregates with their frames, use cases, ports and read models that do not touch an aggregate) and the
     * types of other parts on the flows into it. The common part (shared kernel) gets no diagram of its own.
     */
    private static List<DiagramSpec> partitions(final ArchitectureModel model,
            final DddlensConfiguration configuration,
            final DiagramNaming naming, final Labels labels) {
        final Partitioning partitioning = model.partitioning();
        if (!partitioning.declared() || !configuration.partitions().perPartition()) {
            return List.of();
        }
        final PartitionKind kind = partitioning.assignments().kind();
        final List<DiagramSpec> specs = new ArrayList<>();
        for (final Partition partition : partitioning.assignments().partitions()) {
            if (partition.common()) {
                continue;
            }
            // Aggregate roots first, so that the diagram is laid out around them. Only the carrying roles are flow
            // targets: identities, value objects and entities appear in the frame of their aggregate, and as targets
            // they would pull in every type that merely uses an identifier. DomainLifeCycles knows no types without
            // a DDD role and rejects commands as targets; all of them still appear on the flows into the part.
            final List<TypeRef> focus = new ArrayList<>(partitioning.assignments().typesOf(partition.name()).stream()
                .filter(type -> FOCUS_ROLES.stream().anyMatch(role -> model.rolesOf(type).has(role)))
                .toList());
            focus.sort(Comparator.comparing((TypeRef type) -> !model.rolesOf(type).has(Role.AGGREGATE_ROOT))
                .thenComparing(TypeRef::qualifiedName));
            if (!focus.isEmpty()) {
                specs.add(new DiagramSpec(naming.id(DiagramKind.DOMAIN_PARTITION, kind.diagramPrefix(naming.legacy())
                    + partition.fileId()), DiagramKind.DOMAIN_PARTITION, labels.get("diagram.partition."
                        + kind.fileName(), partition.name()), focus));
            }
        }
        return specs;
    }

    /**
     * Returns the name of a frame in file names: the simple name, with the last package segment in front if another
     * root of the picture has the same simple name.
     */
    private static String frameName(final TypeRef root, final ArchitectureModel model) {
        final long same = new DiagramContent().pictureFrames(model).keySet().stream()
            .filter(other -> other.simpleName().equals(root.simpleName())).count();
        final String packageName = root.packageName();
        return same > 1 ? packageName.substring(packageName.lastIndexOf('.') + 1) + "-" + root.simpleName()
            : root.simpleName();
    }

    private static List<TypeRef> resolve(final List<String> names, final DddlensConfiguration configuration,
            final ArchitectureModel model) {
        return names.stream().map(name -> configuration.resolveType(name, model.types().keySet())).toList();
    }

    private static List<TypeRef> flowsOf(final TypeRef aggregate, final Map<String, List<String>> flows,
            final DddlensConfiguration configuration, final ArchitectureModel model) {
        return flows.entrySet().stream()
            .filter(entry -> configuration.resolveType(entry.getKey(), model.types().keySet()).equals(aggregate))
            .flatMap(entry -> entry.getValue().stream())
            .map(flow -> configuration.resolveType(flow, model.types().keySet()))
            .toList();
    }

    /**
     * The flows of an aggregate: those the configuration names, then, as convention {@code aggregateFlows}, the
     * projections and reading ports that read this aggregate only.
     */
    private static List<TypeRef> aggregateFlows(final TypeRef aggregate, final DddlensConfiguration configuration,
            final ArchitectureModel model) {
        final List<TypeRef> flows = new ArrayList<>(flowsOf(aggregate, configuration.diagrams().aggregateFlows(),
            configuration, model));
        if (configuration.conventions().holds(Convention.AGGREGATE_FLOWS)) {
            model.roles().forEach((type, roles) -> {
                final Set<TypeRef> read = new TreeSet<>();
                Stream.of(roles.dddRole(), roles.hexagonalRole()).flatMap(Optional::stream).forEach(role -> {
                    read.addAll(role.effective().details().projectionOf());
                    read.addAll(role.effective().details().readsFrom());
                });
                if (read.size() == 1 && read.contains(aggregate) && !flows.contains(type)) {
                    flows.add(type);
                }
            });
            // a read model of several aggregates belongs to the one of its own part
            final var parts = model.partitioning().assignments().byType();
            model.typesWithRole(Role.READ_MODEL).forEach(type -> {
                final Set<TypeRef> sources = new TreeSet<>();
                model.rolesOf(type).dddRole().ifPresent(role -> sources.addAll(role.details().projectionOf()));
                if (sources.size() > 1 && sources.contains(aggregate) && parts.containsKey(type)
                    && !flows.contains(type) && sources.stream().filter(source -> parts.containsKey(source)
                        && parts.get(source).partition().equals(parts.get(type).partition())).toList()
                        .equals(List.of(aggregate))) {
                    flows.add(type);
                }
            });
        }
        return flows;
    }
}
