package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.view.ApplicationCard;
import de.kimmlingen.dddlens.application.model.view.ElementRef;
import de.kimmlingen.dddlens.application.model.view.View;
import de.kimmlingen.dddlens.application.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.port.out.TextFilePort;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Assembles the views of the web UI from the outputs of the last runs and the index across the applications. The
 * browser shows the views as they are; every decision about what belongs where is made here.
 */
public class ViewAssemblyService {

    /** Above this number of types a part shows its roots, ports and use cases only. */
    static final int PART_DETAIL_LIMIT = 40;

    /** Hits listed per kind in the search; further hits are counted. */
    private static final int SEARCH_PER_KIND = 5;

    private static final Set<String> CODE_SOURCES = Set.of("CODE_MARKER_DLC", "JMOLECULES");

    private static final Set<String> MEMBER_RELATIONS = Set.of("CONTAINS", "IDENTIFIED_BY");

    /** Diagrams of the whole application: the domain overview, the overviews of the adapters, the modules, topics. */
    private static final Set<String> OVERVIEWS = Set.of("DOMAIN_OVERVIEW", "DOMAIN_MODEL", "DOMAIN_TOPIC",
        "ADAPTER_IN_OVERVIEW", "ADAPTER_OUT_OVERVIEW", "MODULES");

    /** Diagrams that centre on one type: an aggregate, an area of the domain picture, an adapter. */
    private static final Set<String> TYPE_DIAGRAMS = Set.of("DOMAIN_AGGREGATE", "DOMAIN_AREA", "ADAPTER_IN_DETAIL",
        "ADAPTER_OUT_DETAIL");

    private final TextFilePort files;

    private final SourceFilePort sources;

    /**
     * Creates the service.
     *
     * @param files   to tell which files of the last full run exist
     * @param sources to find the source file of a type
     */
    public ViewAssemblyService(final TextFilePort files, final SourceFilePort sources) {
        this.files = Objects.requireNonNull(files, "files");
        this.sources = Objects.requireNonNull(sources, "sources");
    }

    /**
     * Assembles a view.
     *
     * @param snapshot the read workspace
     * @param index    its index
     * @param query    which view
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application or element
     */
    public View assemble(final WorkspaceSnapshot snapshot, final WorkspaceIndex index, final ViewQuery query) {
        return switch (query) {
            case ViewQuery.Status ignored -> status(snapshot);
            case ViewQuery.System ignored -> system(snapshot);
            case ViewQuery.Application q -> application(snapshot, index, loaded(snapshot, q.application()));
            case ViewQuery.Types q -> types(snapshot, model(snapshot, q.application()), q);
            case ViewQuery.Part q -> part(snapshot, index, model(snapshot, q.application()), q.part());
            case ViewQuery.UseCase q -> useCase(snapshot, index, model(snapshot, q.application()), q.entry());
            case ViewQuery.Type q -> type(snapshot, index, model(snapshot, q.application()), q.type());
            case ViewQuery.Reach q -> reach(index, q);
            case ViewQuery.Interface q -> anInterface(snapshot, index, model(snapshot, q.application()), q.type());
            case ViewQuery.Search q -> new View.Search(q.query(), index.searchGroups(q.query(), q.all()
                ? Integer.MAX_VALUE : SEARCH_PER_KIND));
            // the state is chosen by the caller, which passes the snapshot of that state
            case ViewQuery.At q -> assemble(snapshot, index, q.query());
        };
    }

    /**
     * Returns the state when no workspace is open.
     *
     * @return the state
     */
    public View.Status closed() {
        return new View.Status(false, null, null, List.of(), List.of());
    }

    // ---------------------------------------------------------------------------------------------- status, system

    /**
     * Returns the state of the open workspace.
     *
     * @param snapshot the read workspace
     * @return the state
     */
    public View.Status status(final WorkspaceSnapshot snapshot) {
        return new View.Status(true, snapshot.name(), snapshot.workspace().file().toString(), cards(snapshot),
            snapshot.workspace().outputFolders().stream().map(Path::toString).toList());
    }

    private List<ApplicationCard> cards(final WorkspaceSnapshot snapshot) {
        return snapshot.applications().values().stream().map(ViewAssemblyService::card).toList();
    }

    /**
     * Makes the card of an application.
     *
     * @param loaded the application with its outputs
     * @return the card
     */
    static ApplicationCard card(final LoadedApplication loaded) {
        final ExportedModel model = loaded.model();
        final boolean failed = loaded.record() != null && !loaded.record().successful();
        final ApplicationCard.State state;
        if (failed) {
            state = ApplicationCard.State.RUN_FAILED;
        } else if (model != null) {
            state = ApplicationCard.State.OK;
        } else {
            state = loaded.record() == null ? ApplicationCard.State.NEVER_RUN : ApplicationCard.State.EXPORT_MISSING;
        }
        final String version = model != null && model.application().version() != null
            ? model.application().version() : loaded.application().version();
        final String revision = model == null || model.application().revisionCommit() == null ? null
            : model.application().revisionCommit().substring(0, Math.min(7,
                model.application().revisionCommit().length()));
        return new ApplicationCard(ElementRef.application(loaded.name()), version, revision, loaded.exported(), state,
            failed ? loaded.record().stage().name() : null, failed ? loaded.record().message() : null,
            model == null ? null : metrics(model), loaded.quick(), loaded.pending());
    }

    /**
     * Computes the key figures of a model export.
     *
     * @param model the export
     * @return types, types without role, findings and use cases
     */
    static ApplicationCard.Metrics metrics(final ExportedModel model) {
        final int withoutRole = (int) model.types().stream().filter(type -> type.roles().isEmpty()).count();
        final int errors = (int) model.findings().stream().filter(finding -> "ERROR".equals(finding.severity()))
            .count();
        final int warnings = (int) model.findings().stream().filter(finding -> "WARNING".equals(finding.severity()))
            .count();
        return new ApplicationCard.Metrics(model.types().size(), withoutRole, model.findings().size(), errors,
            warnings, model.views().useCases().size());
    }

    private View.System system(final WorkspaceSnapshot snapshot) {
        final List<View.ExternalRow> callers = new ArrayList<>();
        final List<View.ExternalRow> externals = new ArrayList<>();
        final List<View.RelationRow> relations = new ArrayList<>();
        final ExportedSystem system = snapshot.system();
        if (system != null) {
            for (final ExportedSystem.Participant participant : system.participants()) {
                if (!"external".equals(participant.type())) {
                    continue;
                }
                final ElementRef ref = new ElementRef(ElementRef.Kind.EXTERNAL, null, participant.name(),
                    participant.name());
                final boolean onlyCalls = system.interfaceRelations().stream()
                    .anyMatch(link -> link.from().equals(participant.name()))
                    && system.interfaceRelations().stream().noneMatch(link -> link.to().equals(participant.name()));
                final View.ExternalRow row = new View.ExternalRow(ref, snapshot.workspace().applications().stream()
                    .anyMatch(application -> application.name().equals(participant.name())) ? null
                        : description(snapshot, participant.name()), "planned".equals(participant.state()));
                (onlyCalls ? callers : externals).add(row);
            }
            final Set<String> seen = new LinkedHashSet<>();
            for (final ExportedSystem.InterfaceLink link : system.interfaceRelations()) {
                final String via = link.interfaceType() == null ? null : ElementRef.simple(link.interfaceType());
                if (seen.add(link.from() + "|" + link.to() + "|" + via)) {
                    relations.add(new View.RelationRow(participant(snapshot, link.from()),
                        participant(snapshot, link.to()), via, link.source()));
                }
            }
        }
        final List<View.Node> nodes = new ArrayList<>();
        callers.forEach(row -> nodes.add(systemNode(row.ref(), row.description(), "CALLER")));
        cards(snapshot).forEach(card -> nodes.add(systemNode(card.ref(), card.version(), "APPLICATION")));
        externals.forEach(row -> nodes.add(systemNode(row.ref(), row.description(),
            row.planned() ? "PLANNED" : "EXTERNAL")));
        final Path systemDirectory = snapshot.workspace().system().output();
        return new View.System(snapshot.name(), callers, cards(snapshot), externals, relations, nodes,
            system == null ? List.of() : systemEdges(system, nodes),
            join(systemPictures(snapshot, systemDirectory), existing(snapshot, systemDirectory,
                List.of("index.html", "diagrams.md"))));
    }

    private static View.Node systemNode(final ElementRef ref, final String note, final String style) {
        return new View.Node(ref.id(), ref, ref.label(), note, null, style);
    }

    /**
     * The dependencies of the drawn system: one line from the user to the used participant, labelled with the kind of
     * the relation between the contexts (a {@code ?} marks a kind suggested by dddlens), and weaker lines where a
     * context only uses the concepts of another one.
     */
    private static List<View.Edge> systemEdges(final ExportedSystem system, final List<View.Node> nodes) {
        final Set<String> ids = new LinkedHashSet<>(nodes.stream().map(View.Node::id).toList());
        final Map<String, String> kinds = new LinkedHashMap<>();
        for (final ExportedSystem.ContextLink link : system.contextRelations()) {
            kinds.put(link.downstream() + "|" + link.upstream(), contextLabel(link));
        }
        final Map<String, View.Edge> edges = new LinkedHashMap<>();
        for (final ExportedSystem.InterfaceLink link : system.interfaceRelations()) {
            final String key = link.from() + "|" + link.to();
            if (ids.contains(link.from()) && ids.contains(link.to()) && !link.from().equals(link.to())) {
                edges.putIfAbsent(key, new View.Edge(link.from(), link.to(), kinds.get(key), false));
            }
        }
        for (final ExportedSystem.ContextLink link : system.contextRelations()) {
            final String key = link.downstream() + "|" + link.upstream();
            if (ids.contains(link.downstream()) && ids.contains(link.upstream())) {
                edges.putIfAbsent(key, new View.Edge(link.downstream(), link.upstream(), kinds.get(key), false));
            }
        }
        for (final ExportedSystem.ConceptLink link : system.conceptLinks()) {
            final String key = link.from() + "|" + link.to();
            if (ids.contains(link.from()) && ids.contains(link.to())) {
                edges.putIfAbsent(key, new View.Edge(link.from(), link.to(), "CONCEPTS", true));
            }
        }
        return List.copyOf(edges.values());
    }

    private static String contextLabel(final ExportedSystem.ContextLink link) {
        if (link.kind() == null) {
            return null;
        }
        final String abbreviation = RelationKind.ofFileName(link.kind()).map(kind -> switch (kind) {
            case PARTNERSHIP -> "P";
            case SHARED_KERNEL -> "SK";
            case CUSTOMER_SUPPLIER -> "C/S";
            case CONFORMIST -> "CF";
            case ANTICORRUPTION_LAYER -> "ACL";
            case OPEN_HOST_SERVICE -> "OHS";
            case PUBLISHED_LANGUAGE -> "PL";
        }).orElse(link.kind());
        return "suggested".equals(link.kindOrigin()) ? abbreviation + "?" : abbreviation;
    }

    private static String description(final WorkspaceSnapshot snapshot, final String name) {
        try {
            return snapshot.workspace().external(name).description();
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private static ElementRef participant(final WorkspaceSnapshot snapshot, final String name) {
        return snapshot.applications().containsKey(name) ? ElementRef.application(name)
            : new ElementRef(ElementRef.Kind.EXTERNAL, null, name, name);
    }

    // ---------------------------------------------------------------------------------------------- application

    private View.Application application(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded) {
        final ApplicationCard card = card(loaded);
        final ExportedModel model = loaded.model();
        if (model == null) {
            return new View.Application(card, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());
        }
        final String name = loaded.name();
        final Aggregates aggregates = aggregates(name, model);
        final List<View.UseCaseRow> useCases = model.views().useCases().stream()
            .map(useCase -> useCaseRow(index, name, model, useCase))
            .sorted(Comparator.comparing((View.UseCaseRow row) -> row.part() == null ? "" : row.part().label())
                .thenComparing(row -> row.ref().label()))
            .toList();
        final List<View.PartRow> parts = model.views().partitions().stream()
            .map(partition -> new View.PartRow(part(name, partition.name()), partition.kind(),
                partition.classification(), partition.types(), (int) useCases.stream()
                    .filter(row -> row.part() != null && row.part().id().equals(partition.name())).count()))
            .toList();
        final List<View.ModuleRow> modules = model.views().modules().stream()
            .map(module -> new View.ModuleRow(module.name(), module.analysed() ? module.layer() : null,
                module.analysed()))
            .toList();
        final List<View.TableRow> tables = tables(model).stream()
            .map(table -> new View.TableRow(new ElementRef(ElementRef.Kind.TABLE, null, table, table),
                index.reach(ElementRef.Kind.TABLE, table).size()))
            .toList();
        final List<ApplicationCard.Finding> findings = model.findings().stream()
            .map(finding -> finding(name, finding)).toList();
        final Path output = loaded.application().output().directory();
        return new View.Application(card, aggregates.rows(), aggregates.nodes(), aggregates.edges(), parts, modules,
            useCases, index.interfaces(name), tables, findings,
            join(pictures(snapshot, loaded, diagram -> OVERVIEWS.contains(diagram.kind())),
                existing(snapshot, output, List.of("architecture.html", "architektur.html", "index.html", "README.md",
                    "report.html", "report.md",
                    "rollenbericht.md", "zuordnungsbericht.html", "zuordnungsbericht.md", "build.log"))));
    }

    /** The aggregates of an application as a list and as a drawing. */
    private record Aggregates(List<View.AggregateRow> rows, List<View.Node> nodes, List<View.Edge> edges) {
    }

    /**
     * Collects the aggregates: each root with the types reached from it by containment or identity, without
     * crossing into another aggregate; the repository managing it; the use cases changing or only reading it. The
     * drawing has one group per aggregate, so that a type shared by two aggregates appears in both, and dashed lines
     * where a type refers to another aggregate by its identity.
     */
    private static Aggregates aggregates(final String application, final ExportedModel model) {
        final List<ExportedType> roots = model.types().stream().filter(type -> hasRole(type, "AGGREGATE_ROOT"))
            .sorted(Comparator.comparing(type -> ElementRef.simple(type.name()))).toList();
        final Set<String> rootNames = new LinkedHashSet<>(roots.stream().map(ExportedType::name).toList());
        final List<View.AggregateRow> rows = new ArrayList<>();
        final List<View.Node> nodes = new ArrayList<>();
        final List<View.Edge> edges = new ArrayList<>();
        for (final ExportedType root : roots) {
            final String group = "aggregate:" + root.name();
            nodes.add(new View.Node(group, ElementRef.type(application, root.name()), ElementRef.simple(root.name()),
                "AGGREGATE", null, "AGGREGATE"));
            nodes.add(new View.Node(memberId(root.name(), root.name()), ElementRef.type(application, root.name()),
                ElementRef.simple(root.name()), roleText(root), group, "ROOT"));
            final List<View.AggregateMember> members = new ArrayList<>();
            final Set<String> reached = new LinkedHashSet<>(List.of(root.name()));
            final List<String> open = new ArrayList<>(List.of(root.name()));
            while (!open.isEmpty()) {
                final String holder = open.removeFirst();
                for (final ExportedRelation relation : model.relations()) {
                    if (!relation.from().equals(holder) || !MEMBER_RELATIONS.contains(relation.kind())
                        || rootNames.contains(relation.to()) || !reached.add(relation.to())) {
                        continue;
                    }
                    final Optional<ExportedType> member = model.type(relation.to());
                    if (member.isEmpty()) {
                        continue;
                    }
                    open.add(relation.to());
                    members.add(new View.AggregateMember(ElementRef.type(application, relation.to()),
                        member.get().roles().isEmpty() ? null : member.get().roles().getFirst().role(),
                        relation.kind(), ElementRef.type(application, holder)));
                    nodes.add(new View.Node(memberId(root.name(), relation.to()),
                        ElementRef.type(application, relation.to()), ElementRef.simple(relation.to()),
                        roleText(member.get()), group, "TYPE"));
                    edges.add(new View.Edge(memberId(root.name(), holder), memberId(root.name(), relation.to()),
                        relation.label(), false));
                }
            }
            for (final ExportedRelation relation : model.relations()) {
                if ("REFERENCES_BY_ID".equals(relation.kind()) && reached.contains(relation.from())
                    && rootNames.contains(relation.to()) && !relation.to().equals(root.name())) {
                    edges.add(new View.Edge(memberId(root.name(), relation.from()),
                        memberId(relation.to(), relation.to()), relation.label(), true));
                }
            }
            final String repository = model.relations().stream()
                .filter(relation -> "MANAGES".equals(relation.kind()) && relation.to().equals(root.name()))
                .map(ExportedRelation::from).findFirst().orElse(null);
            int writing = 0;
            int reading = 0;
            for (final ExportedViews.UseCase useCase : model.views().useCases()) {
                final Set<String> access = new LinkedHashSet<>(useCase.aggregates().stream()
                    .filter(candidate -> candidate.aggregate().equals(root.name()))
                    .map(ExportedViews.AggregateAccess::access).toList());
                if (access.contains("WRITE")) {
                    writing++;
                } else if (!access.isEmpty()) {
                    reading++;
                }
            }
            final String part = model.views().partOf(root.name());
            rows.add(new View.AggregateRow(ElementRef.type(application, root.name()),
                part == null ? null : part(application, part),
                repository == null ? null : ElementRef.type(application, repository), writing, reading, members));
        }
        return new Aggregates(rows, nodes, edges.stream().distinct().toList());
    }

    private static String memberId(final String root, final String type) {
        return "aggregate:" + root + ":" + type;
    }

    private static View.UseCaseRow useCaseRow(final WorkspaceIndex index, final String application,
            final ExportedModel model, final ExportedViews.UseCase useCase) {
        final List<String> callers = new ArrayList<>(useCase.operations());
        index.startedBy(application, useCase.entry()).stream().map(ElementRef::application).distinct()
            .forEach(callers::add);
        final String part = partOf(model, useCase);
        return new View.UseCaseRow(ElementRef.useCase(application, useCase.entry()),
            part == null ? null : part(application, part), useCase.kind(), callers, useCase.openEnds().size());
    }

    private static String partOf(final ExportedModel model, final ExportedViews.UseCase useCase) {
        final String own = model.views().partOf(useCase.entry());
        if (own != null) {
            return own;
        }
        return useCase.participants().stream().map(ExportedViews.Participant::part).filter(Objects::nonNull)
            .findFirst().orElse(null);
    }

    private static Set<String> tables(final ExportedModel model) {
        final Set<String> tables = new TreeSet<>();
        if (model.edges() != null) {
            model.edges().persistenceTypes().stream().map(ExportedEdges.PersistenceType::table)
                .filter(Objects::nonNull).forEach(tables::add);
        }
        model.views().useCases().forEach(useCase -> useCase.endpoints().stream()
            .filter(endpoint -> "TABLE".equals(endpoint.kind())).forEach(endpoint -> tables.add(endpoint.name())));
        return tables;
    }

    private static ApplicationCard.Finding finding(final String application, final ExportedFinding finding) {
        return new ApplicationCard.Finding(finding.code(), finding.severity(), finding.message(),
            finding.type() == null ? null : ElementRef.type(application, finding.type()));
    }

    private static ElementRef part(final String application, final String name) {
        return new ElementRef(ElementRef.Kind.PART, application, name, name);
    }

    // ---------------------------------------------------------------------------------------------- types

    private View.Types types(final WorkspaceSnapshot snapshot, final LoadedApplication loaded,
            final ViewQuery.Types query) {
        final ExportedModel model = loaded.model();
        final List<View.TypeRow> all = model.types().stream().map(type -> new View.TypeRow(
            ElementRef.type(loaded.name(), type.name()), type.roles().stream().map(ExportedRole::role).toList(),
            type.roles().isEmpty() ? null : type.roles().getFirst().sourceKind(), type.layer(), type.module(),
            model.views().partOf(type.name()))).toList();
        final String text = blank(query.text()) ? null : query.text().trim().toLowerCase(Locale.ROOT);
        final List<View.TypeRow> rows = all.stream()
            .filter(row -> text == null || row.ref().label().toLowerCase(Locale.ROOT).contains(text))
            .filter(row -> blank(query.role()) || row.roles().contains(query.role()))
            .filter(row -> blank(query.source()) || query.source().equals(row.source()))
            .filter(row -> blank(query.layer()) || query.layer().equals(row.layer()))
            .filter(row -> blank(query.part()) || query.part().equals(row.part()))
            .filter(row -> !query.withoutRole() || row.roles().isEmpty())
            .sorted(Comparator.comparing((View.TypeRow row) -> row.ref().label()).thenComparing(row -> row.ref().id()))
            .toList();
        return new View.Types(ElementRef.application(loaded.name()), all.size(), rows,
            distinct(all.stream().flatMap(row -> row.roles().stream())),
            distinct(all.stream().map(View.TypeRow::source)), distinct(all.stream().map(View.TypeRow::layer)),
            distinct(all.stream().map(View.TypeRow::part)));
    }

    private static List<String> distinct(final Stream<String> values) {
        return values.filter(Objects::nonNull).collect(java.util.stream.Collectors.toCollection(TreeSet::new))
            .stream().toList();
    }

    private static boolean blank(final String value) {
        return value == null || value.isBlank();
    }

    // ---------------------------------------------------------------------------------------------- part

    private View.Part part(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final ExportedModel model = loaded.model();
        final String application = loaded.name();
        final ExportedViews.Partition partition = model.views().partitions().stream()
            .filter(candidate -> candidate.name().equals(name)).findFirst()
            .orElseThrow(() -> unknown("part " + name + " of " + application));
        final List<ExportedType> members = model.types().stream()
            .filter(type -> name.equals(model.views().partOf(type.name()))).toList();
        final Set<String> memberNames = new LinkedHashSet<>(members.stream().map(ExportedType::name).toList());
        final List<View.Node> nodes = new ArrayList<>();
        final List<View.Edge> edges = new ArrayList<>();
        final Set<String> placed = new LinkedHashSet<>();
        final boolean detailed = members.size() <= PART_DETAIL_LIMIT;
        for (final ExportedType root : members.stream().filter(type -> hasRole(type, "AGGREGATE_ROOT")).toList()) {
            final String group = "aggregate:" + root.name();
            nodes.add(new View.Node(group, ElementRef.type(application, root.name()), ElementRef.simple(root.name()),
                "AGGREGATE", null, "AGGREGATE"));
            nodes.add(node(application, root, group, "ROOT"));
            placed.add(root.name());
            if (detailed) {
                for (final ExportedRelation relation : model.relations()) {
                    if (relation.from().equals(root.name()) && MEMBER_RELATIONS.contains(relation.kind())
                        && memberNames.contains(relation.to()) && placed.add(relation.to())) {
                        model.type(relation.to()).ifPresent(member -> nodes.add(node(application, member, group,
                            "TYPE")));
                        edges.add(new View.Edge(root.name(), relation.to(), relation.label(), false));
                    }
                }
            }
        }
        for (final ExportedType member : members) {
            if (placed.contains(member.name())) {
                continue;
            }
            final boolean port = hasRole(member, "SECONDARY_PORT") || hasRole(member, "REPOSITORY");
            final boolean adapter = hasRole(member, "SECONDARY_ADAPTER");
            if (detailed || port) {
                nodes.add(node(application, member, null, port ? "PORT" : adapter ? "ADAPTER" : "TYPE"));
                placed.add(member.name());
            }
        }
        final List<View.UseCaseRow> useCases = new ArrayList<>();
        for (final ExportedViews.UseCase useCase : model.views().useCases()) {
            if (!name.equals(partOf(model, useCase)) && useCase.participants().stream()
                .noneMatch(participant -> name.equals(participant.part()))) {
                continue;
            }
            useCases.add(useCaseRow(index, application, model, useCase));
            final String id = "use-case:" + useCase.entry();
            nodes.add(new View.Node(id, ElementRef.useCase(application, useCase.entry()),
                ElementRef.useCaseLabel(useCase.entry()), useCase.kind(), null, "USE_CASE"));
            final Set<String> linked = new LinkedHashSet<>();
            for (final ExportedViews.AggregateAccess access : useCase.aggregates()) {
                if (placed.contains(access.aggregate()) && linked.add(access.aggregate())) {
                    edges.add(new View.Edge(id, access.aggregate(), access.access(), false));
                }
            }
            for (final ExportedViews.Participant participant : useCase.participants()) {
                if (placed.contains(participant.type()) && linked.add(participant.type())) {
                    edges.add(new View.Edge(id, participant.type(), null, false));
                }
            }
        }
        for (final ExportedRelation relation : model.relations()) {
            if (placed.contains(relation.from()) && placed.contains(relation.to())
                && !MEMBER_RELATIONS.contains(relation.kind()) && !relation.from().equals(relation.to())) {
                edges.add(new View.Edge(relation.from(), relation.to(), null, true));
            }
        }
        final List<View.PartUse> uses = partition.uses().stream()
            .map(use -> new View.PartUse(part(application, use.upstream()), use.kind(), use.evidence())).toList();
        final List<View.PartUse> usedBy = model.views().partitions().stream()
            .flatMap(other -> other.uses().stream().filter(use -> use.upstream().equals(name))
                .map(use -> new View.PartUse(part(application, other.name()), use.kind(), use.evidence())))
            .toList();
        final List<View.Node> distinctNodes = nodes.stream().collect(java.util.stream.Collectors.toMap(
            View.Node::id, node -> node, (first, second) -> first, LinkedHashMap::new)).values().stream().toList();
        return new View.Part(part(application, name), partition.kind(), partition.classification(),
            partition.description(), distinctNodes, edges.stream().distinct().toList(), uses, usedBy,
            useCases.stream().sorted(Comparator.comparing(row -> row.ref().label())).toList(),
            pictures(snapshot, loaded, diagram -> "DOMAIN_PARTITION".equals(diagram.kind())
                && name.equals(diagram.subject())));
    }

    private static View.Node node(final String application, final ExportedType type, final String group,
            final String style) {
        return new View.Node(type.name(), ElementRef.type(application, type.name()), ElementRef.simple(type.name()),
            roleText(type), group, style);
    }

    private static String roleText(final ExportedType type) {
        return type.roles().isEmpty() ? "ohne Rolle" : type.roles().getFirst().role();
    }

    private static boolean hasRole(final ExportedType type, final String role) {
        return type.roles().stream().anyMatch(candidate -> candidate.role().equals(role));
    }

    // ---------------------------------------------------------------------------------------------- use case

    private View.UseCase useCase(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String entry) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final ExportedViews.UseCase useCase = index.useCases(application).get(entry);
        if (useCase == null) {
            throw unknown("use case " + entry + " of " + application);
        }
        final Set<String> open = new LinkedHashSet<>(useCase.openEnds().stream().map(ExportedViews.OpenEnd::at)
            .toList());
        final Map<String, List<View.Box>> columns = new LinkedHashMap<>();
        List.of("CALLERS", "ENTRY", "APPLICATION", "DOMAIN", "EXIT", "TARGETS")
            .forEach(key -> columns.put(key, new ArrayList<>()));
        for (final ElementRef caller : index.startedBy(application, entry)) {
            columns.get("CALLERS").add(new View.Box(caller, caller.application() + " · " + caller.label(), null,
                false));
        }
        useCase.operations().forEach(operation -> columns.get("CALLERS").add(new View.Box(null, operation, "HTTP",
            false)));
        for (final ExportedViews.Participant participant : useCase.participants()) {
            final String column = switch (participant.layer()) {
                case "INBOUND_ADAPTER", "INBOUND_PORT" -> "ENTRY";
                case "APPLICATION" -> "APPLICATION";
                case "DOMAIN" -> "DOMAIN";
                default -> "EXIT";
            };
            final ExportedType type = model.type(participant.type()).orElse(null);
            columns.get(column).add(new View.Box(ElementRef.type(application, participant.type()),
                ElementRef.simple(participant.type()), type == null ? participant.layer() : roleText(type),
                open.contains(participant.type())));
        }
        for (final String at : open) {
            if (useCase.participants().stream().noneMatch(participant -> participant.type().equals(at))) {
                columns.get("APPLICATION").add(new View.Box(ElementRef.type(application, at), ElementRef.simple(at),
                    "ohne Rolle", true));
            }
        }
        for (final ExportedViews.Endpoint endpoint : useCase.endpoints()) {
            final ElementRef target = WorkspaceIndex.target(endpoint);
            columns.get("TARGETS").add(new View.Box(target, target.label(), endpoint.access(), false,
                endpoint.configured()));
        }
        final String part = partOf(model, useCase);
        final String simple = ElementRef.simple(entry);
        return new View.UseCase(ElementRef.useCase(application, entry), part == null ? null
            : part(application, part), useCase.kind(), useCase.input() == null ? null
                : ElementRef.type(application, useCase.input()),
            columns.entrySet().stream().map(column -> new View.Column(column.getKey(), column.getValue())).toList(),
            useCase.openEnds().stream().map(end -> new View.OpenEnd(ElementRef.type(application, end.at()),
                end.reason())).toList(),
            useCase.continuations().stream().map(continuation -> new View.Continuation(
                ElementRef.application(continuation.application()), continuation.via(), continuation.certainty(),
                continuation.useCases().stream().map(started -> ElementRef.useCase(continuation.application(),
                    started)).toList())).toList(),
            index.startedBy(application, entry),
            pictures(snapshot, loaded, diagram -> ("USE_CASE".equals(diagram.kind())
                || "SEQUENCE".equals(diagram.kind())) && entry.equals(diagram.subject())
                || callerWithoutInterface(diagram, useCase)));
    }

    // ---------------------------------------------------------------------------------------------- type

    private View.Type type(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final ExportedType type = model.type(name).orElseThrow(() -> unknown("type " + name + " of " + application));
        final List<View.RoleRow> roles = type.roles().stream().map(role -> new View.RoleRow(role.family(),
            role.role(), role.sourceKind(), role.sourceRef(), role.details(), role.overruled())).toList();
        final boolean editable = type.roles().stream().noneMatch(role -> CODE_SOURCES.contains(role.sourceKind()));
        final String part = model.views().partOf(name);
        final List<View.RelationOfType> relations = new ArrayList<>();
        for (final ExportedRelation relation : model.relations()) {
            if (relation.from().equals(name) && !relation.to().equals(name)) {
                relations.add(new View.RelationOfType(relation.kind(), relation.label(),
                    ElementRef.type(application, relation.to()), true));
            } else if (relation.to().equals(name) && !relation.from().equals(name)) {
                relations.add(new View.RelationOfType(relation.kind(), relation.label(),
                    ElementRef.type(application, relation.from()), false));
            }
        }
        final List<ApplicationCard.Finding> findings = model.findings().stream()
            .filter(finding -> name.equals(finding.type())).map(finding -> finding(application, finding)).toList();
        return new View.Type(ElementRef.type(application, name), type.kind(), roles, editable, type.layer(),
            type.module(), part == null ? null : part(application, part), index.occurrences(application, name),
            relations, findings, source(snapshot, loaded, name),
            pictures(snapshot, loaded, diagram -> TYPE_DIAGRAMS.contains(diagram.kind())
                && (diagram.about(name) || diagram.implementing(name))));
    }

    /**
     * Tells where the source of a type is.
     *
     * @param snapshot the read workspace
     * @param loaded   the application
     * @param type     qualified name
     * @return the information for the view
     */
    View.SourceInfo source(final WorkspaceSnapshot snapshot, final LoadedApplication loaded, final String type) {
        final Optional<Path> project = snapshot.workspace().projectDirectory(loaded.application());
        if (project.isEmpty()) {
            return new View.SourceInfo(false, null, "NO_PROJECT");
        }
        return sources.locate(project.get(), type)
            .map(file -> new View.SourceInfo(true, file.toString(), null))
            .orElseGet(() -> new View.SourceInfo(false, null, "NOT_FOUND"));
    }

    // ---------------------------------------------------------------------------------------------- reach, interface

    private static View.Reach reach(final WorkspaceIndex index, final ViewQuery.Reach query) {
        final ElementRef target = index.target(query.kind(), query.name())
            .orElseGet(() -> new ElementRef(query.kind(), null, query.name(), query.name()));
        return new View.Reach(target, index.reach(query.kind(), query.name()));
    }

    /**
     * The diagram of an inbound adapter that offers no interface of its own, e.g. a controller without generated
     * interface, belongs to the use cases it calls: there is no other element of the model to show it at.
     */
    private static boolean callerWithoutInterface(final ExportedViews.Diagram diagram,
            final ExportedViews.UseCase useCase) {
        return "ADAPTER_IN_DETAIL".equals(diagram.kind()) && diagram.implemented().isEmpty()
            && useCase.participants().stream().anyMatch(participant -> "CALLER".equals(participant.reach())
                && diagram.about(participant.type()));
    }

    private View.Interface anInterface(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final View.InterfaceRow row = index.interfaces(application).stream()
            .filter(candidate -> candidate.ref().id().equals(name)).findFirst()
            .orElseThrow(() -> unknown("interface " + name + " of " + application));
        final ExportedEdges edges = model.edges() == null ? ExportedEdges.EMPTY : model.edges();
        final List<View.Operation> operations = new ArrayList<>();
        if (row.offered()) {
            edges.inbound().stream().flatMap(inbound -> inbound.apis().stream())
                .filter(api -> api.type().equals(name)).findFirst()
                .ifPresent(api -> api.operations().forEach(operation -> operations.add(new View.Operation(
                    operation.name(), operation.httpMethod(), operation.httpPath(),
                    startedUseCase(index, application, operation.name(), operation.httpMethod(),
                        operation.httpPath())))));
            return new View.Interface(row.ref(), true, operations, index.callers(application, name), null,
                pictures(snapshot, loaded, diagram -> "ADAPTER_IN_DETAIL".equals(diagram.kind())
                    && diagram.implementing(name)));
        }
        edges.outbound().stream().flatMap(outbound -> outbound.clients().stream())
            .filter(client -> client.type().equals(name)).findFirst()
            .ifPresent(client -> client.operations().forEach(operation -> operations.add(new View.Operation(
                operation.name(), operation.httpMethod(), operation.httpPath(), row.other() == null
                    || row.other().kind() != ElementRef.Kind.APPLICATION ? null : startedUseCase(index,
                        row.other().id(), operation.name(), operation.httpMethod(), operation.httpPath())))));
        return new View.Interface(row.ref(), false, operations, List.of(), row.other(), List.of());
    }

    /**
     * Finds the use case an operation starts: the use case whose callers name the operation, by its HTTP method and
     * path or by its name.
     */
    private static ElementRef startedUseCase(final WorkspaceIndex index, final String application,
            final String name, final String method, final String path) {
        final String http = method == null || path == null ? null : method + " " + path;
        return index.useCases(application).values().stream()
            .filter(useCase -> http != null && useCase.operations().contains(http)
                || name != null && useCase.operations().contains(name))
            .findFirst().map(useCase -> ElementRef.useCase(application, useCase.entry())).orElse(null);
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private static LoadedApplication loaded(final WorkspaceSnapshot snapshot, final String application) {
        return snapshot.application(application).orElseThrow(() -> unknown("application " + application));
    }

    private static LoadedApplication model(final WorkspaceSnapshot snapshot, final String application) {
        final LoadedApplication loaded = loaded(snapshot, application);
        if (loaded.model() == null) {
            throw unknown("model export of " + application);
        }
        return loaded;
    }

    /**
     * The images of the diagrams of an application that a predicate picks, as the model export names them: each
     * with the image from nomnoml and the one from PlantUML, relative to the folder of the workspace. Nothing is
     * derived from file names.
     */
    private List<ApplicationCard.FileLink> pictures(final WorkspaceSnapshot snapshot,
            final LoadedApplication loaded, final Predicate<ExportedViews.Diagram> which) {
        if (loaded.model() == null) {
            return List.of();
        }
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final Path output = loaded.application().output().directory();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final ExportedViews.Diagram diagram : loaded.model().views().diagrams()) {
            if (which.test(diagram)) {
                final String nomnoml = inWorkspace(snapshot, base, output, diagram.nomnoml());
                final String plantUml = inWorkspace(snapshot, base, output, diagram.plantUml());
                if (nomnoml != null || plantUml != null) {
                    links.add(new ApplicationCard.FileLink(diagram.title(), nomnoml, plantUml));
                }
            }
        }
        return links;
    }

    /** The two images of the system overview, each in both forms if written. */
    private List<ApplicationCard.FileLink> systemPictures(final WorkspaceSnapshot snapshot, final Path directory) {
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final String name : List.of("system-components", "system-context-map")) {
            final String nomnoml = written(snapshot, base, directory, name + ".svg");
            final String plantUml = written(snapshot, base, directory, name + ".plantuml.svg");
            if (nomnoml != null || plantUml != null) {
                links.add(new ApplicationCard.FileLink(name, nomnoml, plantUml));
            }
        }
        return links;
    }

    private String written(final WorkspaceSnapshot snapshot, final Path base, final Path directory,
            final String name) {
        final Path file = directory.resolve(name).toAbsolutePath().normalize();
        return files.modified(file).isPresent() ? link(snapshot, base, file) : null;
    }

    private static String inWorkspace(final WorkspaceSnapshot snapshot, final Path base, final Path output,
            final String path) {
        return path == null ? null : link(snapshot, base, output.resolve(path).toAbsolutePath().normalize());
    }

    /**
     * The link to a file of a run: its path relative to the folder of the workspace, with {@code ..} for a file in an
     * output folder outside of it. A file outside every folder a run writes to gets none.
     */
    private static String link(final WorkspaceSnapshot snapshot, final Path base, final Path file) {
        final boolean shown = snapshot.workspace().outputFolders().stream().anyMatch(file::startsWith);
        return shown ? base.relativize(file).toString().replace('\\', '/') : null;
    }

    private static List<ApplicationCard.FileLink> join(final List<ApplicationCard.FileLink> first,
            final List<ApplicationCard.FileLink> second) {
        final List<ApplicationCard.FileLink> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }

    private List<ApplicationCard.FileLink> existing(final WorkspaceSnapshot snapshot, final Path directory,
            final List<String> candidates) {
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final String candidate : candidates) {
            final Path file = directory.resolve(candidate).toAbsolutePath().normalize();
            final String link = files.modified(file).isPresent() ? link(snapshot, base, file) : null;
            if (link != null) {
                links.add(new ApplicationCard.FileLink(file.getFileName().toString(), link));
            }
        }
        return links;
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }
}
