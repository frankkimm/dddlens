package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.usecase.ViewLayer;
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
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Builds the architecture page of an application from the model of a run: overview, parts, domain, use cases, ports
 * and adapters, interfaces, persistence and findings. Every cell comes from the model; what the model does not know
 * stays empty. Every table is sorted by its first column; sections without content are left out.
 */
public final class ApplicationPageAssembler {

    private static final Set<FindingCategory> MODULE_FINDINGS = Set.of(FindingCategory.MODULE_DEPENDENCY_OUTWARD,
        FindingCategory.ADAPTER_MODULES_COUPLED, FindingCategory.FRAMEWORK_IN_DOMAIN_MODULE);

    private static final Set<Role> OUTBOUND_PORTS = Set.of(Role.SECONDARY_PORT, Role.REPOSITORY, Role.PORT,
        Role.OUTBOUND_SERVICE);

    /**
     * Builds the page.
     *
     * @param input the model and what the run produced
     * @return the page, named after the application
     */
    public Page assemble(final ApplicationPageInput input) {
        Objects.requireNonNull(input, "input");
        final Run run = new Run(input);
        final List<Section> sections = new ArrayList<>();
        add(sections, input, SectionId.OVERVIEW, run::overview);
        add(sections, input, SectionId.PARTS, run::parts);
        add(sections, input, SectionId.MODULES, run::modules);
        add(sections, input, SectionId.DOMAIN, run::domain);
        add(sections, input, SectionId.USE_CASES, run::useCases);
        add(sections, input, SectionId.PORTS_AND_ADAPTERS, run::portsAndAdapters);
        add(sections, input, SectionId.INTERFACES, run::interfaces);
        add(sections, input, SectionId.PERSISTENCE, run::persistence);
        add(sections, input, SectionId.PROCESSES, run::processes);
        add(sections, input, SectionId.FINDINGS, run::findings);
        return new Page(pageId(input.header().subject()), Text.of(TextKey.PAGE_APPLICATION,
            input.header().subject()), input.header(), sections);
    }

    /**
     * Returns the file name of the page of an application: its name with every character outside letters, digits,
     * dot, hyphen and underscore replaced by a hyphen.
     *
     * @param application the name of the application
     * @return the file name without extension
     */
    public static String pageId(final String application) {
        final String id = application.replaceAll("[^A-Za-z0-9._-]+", "-");
        return id.isEmpty() ? "application" : id;
    }

    private static void add(final List<Section> sections, final ApplicationPageInput input, final SectionId id,
            final Function<SectionId, Optional<Section>> builder) {
        if (input.sections().contains(id)) {
            builder.apply(id).ifPresent(sections::add);
        }
    }

    /**
     * The state of building one page.
     */
    private static final class Run {

        private final ApplicationPageInput input;

        private final ArchitectureModel model;

        private final AdapterModel adapters;

        private final Set<String> anchors = new LinkedHashSet<>();

        Run(final ApplicationPageInput input) {
            this.input = input;
            this.model = input.model();
            this.adapters = model.adapters() == null ? AdapterModel.empty() : model.adapters();
        }

        // --- Overview ------------------------------------------------------------------------------------------

        Optional<Section> overview(final SectionId id) {
            final List<List<Cell>> rows = new ArrayList<>();
            // the way to the system the application belongs to, when its overview was written
            if (input.systemPage() != null) {
                rows.add(List.of(Cell.of(TextKey.METRIC_SYSTEM), Cell.of(TextKey.SYSTEM_OVERVIEW_LINK)
                    .linked("page:" + input.systemPage())));
            }
            rows.add(metric(TextKey.METRIC_AGGREGATES, Integer.toString(model.aggregates().size())));
            rows.add(metric(TextKey.METRIC_USE_CASES, Integer.toString(useCaseTypes().size())));
            rows.add(metric(TextKey.METRIC_PORTS, count(Role.PRIMARY_PORT) + " / " + outboundPorts().size()));
            rows.add(metric(TextKey.METRIC_ADAPTERS, adapters.inbound().size() + " / " + adapters.outbound().size()));
            rows.add(metric(TextKey.METRIC_TYPES, model.types().size() + " / " + model.roles().size()));
            rows.add(metric(TextKey.METRIC_FINDINGS, findings(Severity.ERROR) + " / " + findings(Severity.WARNING)
                + " / " + findings(Severity.INFO)));
            // the key figures of the code, collected while reading the sources; missing when only archives were read
            if (model.code() != null) {
                rows.add(metric(TextKey.METRIC_FILES, Integer.toString(model.code().files())));
                rows.add(metric(TextKey.METRIC_LINES, Long.toString(model.code().lines())));
                if (!model.code().largest().isEmpty()) {
                    rows.add(metric(TextKey.METRIC_LARGEST, String.join(", ", model.code().largest().stream()
                        .map(file -> TypeRef.of(file.type()).simpleName() + " (" + file.lines() + ")").toList())));
                }
            }
            final List<Block> blocks = new ArrayList<>();
            blocks.add(new Block.Paragraph(Text.of(TextKey.GENERATED_FROM, input.header().source(),
                Objects.requireNonNullElse(input.header().generatorVersion(), ""))));
            blocks.add(new Block.Table(List.of(Text.of(TextKey.COL_METRIC), Text.of(TextKey.COL_VALUE)), rows));
            return Section.of(id, blocks, List.of());
        }

        private static List<Cell> metric(final TextKey key, final String value) {
            return List.of(Cell.of(key), Cell.of(value));
        }

        private long count(final Role role) {
            return model.typesWithRole(role).size();
        }

        private long findings(final Severity severity) {
            return model.findings().stream().filter(finding -> finding.severity() == severity).count();
        }

        // --- Parts ---------------------------------------------------------------------------------------------

        Optional<Section> parts(final SectionId id) {
            if (!partitioned()) {
                return Optional.empty();
            }
            final List<Block> blocks = new ArrayList<>();
            diagram(DiagramKind.DOMAIN_OVERVIEW, null).ifPresent(spec -> blocks.add(new Block.DiagramRef(
                key(spec), Text.of(TextKey.CAPTION_PARTS))));
            final List<List<Cell>> rows = new ArrayList<>();
            for (final Partition part : model.partitioning().assignments().partitions()) {
                rows.add(List.of(Cell.of(part.name()).linked("#" + Section.anchorOf("part", part.name())),
                    Cell.of(part.common() ? "shared kernel" : null),
                    Cell.of(part.classification() == null ? null
                        : part.classification().name().toLowerCase(Locale.ROOT).replace('_', ' ')),
                    Cell.of(part.description())));
            }
            sortByFirst(rows);
            Block.Table.of(List.of(Text.of(TextKey.COL_PART), Text.of(TextKey.COL_KIND),
                Text.of(TextKey.COL_CLASSIFICATION), Text.of(TextKey.COL_DESCRIPTION)), rows).ifPresent(blocks::add);
            return Section.of(id, blocks, List.of());
        }

        private boolean partitioned() {
            return model.partitioning() != null && model.partitioning().declared();
        }

        private Optional<String> partOf(final TypeRef type) {
            return partitioned() && type != null ? model.partitioning().assignments().partitionOf(type)
                : Optional.empty();
        }

        /**
         * Splits content by part: one subsection per part with its content, the rest without part directly in the
         * section. Without parts everything goes directly into the section.
         */
        private Optional<Section> perPart(final SectionId id, final String prefix,
                final Function<Predicate<TypeRef>, List<Block>> content) {
            if (!partitioned()) {
                return Section.of(id, content.apply(type -> true), List.of());
            }
            final List<Section> subsections = new ArrayList<>();
            for (final Partition part : model.partitioning().assignments().partitions()) {
                final String name = part.name();
                Section.sub(unique(Section.anchorOf(prefix, name)), Text.of(TextKey.SUB_PART, name),
                    content.apply(type -> partOf(type).filter(name::equals).isPresent()), List.of())
                    .ifPresent(subsections::add);
            }
            return Section.of(id, content.apply(type -> partOf(type).isEmpty()), subsections);
        }

        // --- Modules -------------------------------------------------------------------------------------------

        Optional<Section> modules(final SectionId id) {
            final ModuleFacts facts = model.modules();
            if (facts == null || !facts.active()) {
                return Optional.empty();
            }
            final List<Block> blocks = new ArrayList<>();
            diagram(DiagramKind.MODULES, null).ifPresent(spec -> blocks.add(new Block.DiagramRef(key(spec),
                Text.of(TextKey.CAPTION_MODULES))));
            final List<List<Cell>> rows = new ArrayList<>();
            for (final ModuleInfo module : facts.modules()) {
                rows.add(List.of(Cell.of(module.name()),
                    Cell.of(module.analysed() ? TextKey.valueOf("MODULE_LAYER_" + module.layer().name())
                        : TextKey.MODULE_NOT_ANALYSED),
                    !module.analysed() ? Cell.of((String) null)
                        : Cell.of(module.configured() ? TextKey.LAYER_CONFIGURED : TextKey.LAYER_FROM_ROLES),
                    Cell.of(module.analysed() ? Integer.toString(module.typesWithRole()) : null),
                    Cell.of(String.join(", ", facts.dependencies().stream()
                        .filter(dependency -> dependency.from().equals(module.name())).map(ModuleDependency::to)
                        .toList()))));
            }
            Block.Table.of(List.of(Text.of(TextKey.COL_MODULE), Text.of(TextKey.COL_LAYER),
                Text.of(TextKey.COL_ORIGIN), Text.of(TextKey.COL_TYPES), Text.of(TextKey.COL_DEPENDS_ON)), rows)
                .ifPresent(blocks::add);
            final List<List<Cell>> findings = new ArrayList<>();
            for (final Finding finding : model.findings().stream().filter(finding -> MODULE_FINDINGS
                .contains(finding.category())).sorted().toList()) {
                findings.add(List.of(Cell.code(finding.category().code()), Cell.of(withoutCode(finding))));
            }
            Block.Table.of(List.of(Text.of(TextKey.COL_CODE), Text.of(TextKey.COL_MESSAGE)), findings)
                .ifPresent(blocks::add);
            return Section.of(id, blocks, List.of());
        }

        // --- Domain --------------------------------------------------------------------------------------------

        Optional<Section> domain(final SectionId id) {
            if (model.aggregates().isEmpty()) {
                return applicationModels(id);
            }
            final Optional<Section> section = perPart(id, "part-domain", this::domainBlocks);
            if (section.isEmpty()) {
                return section;
            }
            final List<Section> aggregates = new ArrayList<>();
            for (final TypeRef aggregate : sorted(model.aggregates())) {
                diagram(DiagramKind.DOMAIN_AGGREGATE, aggregate).flatMap(spec -> Section.sub(
                    unique(Section.anchorOf("aggregate", aggregate.simpleName())),
                    Text.of(TextKey.SUB_AGGREGATE, aggregate.simpleName()), List.of(new Block.DiagramRef(key(spec),
                        Text.of(TextKey.CAPTION_AGGREGATE, aggregate.simpleName()))), List.of()))
                    .ifPresent(aggregates::add);
            }
            final Section built = section.get();
            final List<Section> subsections = new ArrayList<>(built.subsections());
            subsections.addAll(aggregates);
            return Optional.of(new Section(built.id(), built.anchor(), built.title(), built.blocks(), subsections));
        }

        private List<Block> domainBlocks(final Predicate<TypeRef> inPart) {
            final List<Block> blocks = new ArrayList<>();
            final List<List<Cell>> rows = new ArrayList<>();
            for (final TypeRef aggregate : model.aggregates()) {
                if (!inPart.test(aggregate)) {
                    continue;
                }
                final Set<TypeRef> members = members(aggregate);
                rows.add(List.of(type(aggregate).linked(diagram(DiagramKind.DOMAIN_AGGREGATE, aggregate).isPresent()
                        ? "#" + Section.anchorOf("aggregate", aggregate.simpleName()) : null),
                    types(targets(aggregate, RelationKind.IDENTIFIED_BY)),
                    types(members.stream().filter(member -> model.rolesOf(member).has(Role.ENTITY)).toList()),
                    types(members.stream().filter(member -> model.rolesOf(member).has(Role.VALUE_OBJECT)).toList()),
                    types(repositories(aggregate))));
            }
            sortByFirst(rows);
            Block.Table.of(List.of(Text.of(TextKey.COL_AGGREGATE), Text.of(TextKey.COL_IDENTITY),
                Text.of(TextKey.COL_ENTITIES), Text.of(TextKey.COL_VALUES), Text.of(TextKey.COL_REPOSITORY)), rows)
                .ifPresent(blocks::add);
            typeList(Role.DOMAIN_SERVICE, inPart).ifPresent(blocks::add);
            typeList(Role.DOMAIN_EVENT, inPart).ifPresent(blocks::add);
            return blocks;
        }

        private Optional<Block> typeList(final Role role, final Predicate<TypeRef> inPart) {
            final List<List<Cell>> rows = new ArrayList<>();
            for (final TypeRef type : model.typesWithRole(role)) {
                if (inPart.test(type)) {
                    rows.add(List.of(type(type), Cell.of(roleName(role))));
                }
            }
            sortByFirst(rows);
            return Block.Table.of(List.of(Text.of(TextKey.COL_TYPE), Text.of(TextKey.COL_ROLE)), rows);
        }

        private Optional<Section> applicationModels(final SectionId id) {
            final List<Block> blocks = new ArrayList<>();
            diagram(DiagramKind.DOMAIN_MODEL, null).or(() -> diagram(DiagramKind.DOMAIN_OVERVIEW, null))
                .ifPresent(spec -> blocks.add(new Block.DiagramRef(key(spec),
                    Text.of(TextKey.CAPTION_DOMAIN_OVERVIEW))));
            final List<List<Cell>> rows = new ArrayList<>();
            for (final TypeRef type : model.typesWithRole(Role.APPLICATION_MODEL)) {
                final TypeInfo info = model.types().get(type);
                rows.add(List.of(type(type), Cell.of(info == null ? null
                    : info.kind().name().toLowerCase(Locale.ROOT))));
            }
            sortByFirst(rows);
            final boolean hasModels = !rows.isEmpty();
            Block.Table.of(List.of(Text.of(TextKey.COL_TYPE), Text.of(TextKey.COL_KIND)), rows)
                .ifPresent(blocks::add);
            typeList(Role.DOMAIN_SERVICE, type -> true).ifPresent(blocks::add);
            return hasModels || blocks.size() > 0 ? Section.of(id, blocks, List.of()) : Optional.empty();
        }

        /** The entities and values of an aggregate: what it contains, directly or through its members. */
        private Set<TypeRef> members(final TypeRef aggregate) {
            final Set<TypeRef> members = new TreeSet<>();
            final List<TypeRef> open = new ArrayList<>(List.of(aggregate));
            while (!open.isEmpty()) {
                final TypeRef current = open.removeFirst();
                for (final TypeRef contained : targets(current, RelationKind.CONTAINS)) {
                    if (!contained.equals(aggregate) && !model.rolesOf(contained).has(Role.AGGREGATE_ROOT)
                        && members.add(contained)) {
                        open.add(contained);
                    }
                }
            }
            return members;
        }

        private List<TypeRef> repositories(final TypeRef aggregate) {
            final Set<TypeRef> repositories = new TreeSet<>();
            for (final TypeRef repository : model.typesWithRole(Role.REPOSITORY)) {
                model.rolesOf(repository).dddRole().map(ResolvedRole::details)
                    .filter(details -> aggregate.equals(details.aggregate())).ifPresent(details ->
                        repositories.add(repository));
            }
            model.relationsOf(List.of(RelationKind.MANAGES)).stream()
                .filter(relation -> relation.to().equals(aggregate)).map(Relation::from).forEach(repositories::add);
            return List.copyOf(repositories);
        }

        private List<TypeRef> targets(final TypeRef from, final RelationKind kind) {
            return model.relationsOf(List.of(kind)).stream().filter(relation -> relation.from().equals(from))
                .map(Relation::to).distinct().sorted().toList();
        }

        // --- Use cases -----------------------------------------------------------------------------------------

        Optional<Section> useCases(final SectionId id) {
            final List<UseCaseView> views = input.useCaseViews();
            if (views == null) {
                return perPart(id, "part-use-cases", inPart -> useCasesWithoutViews(inPart));
            }
            final Optional<Section> section = perPart(id, "part-use-cases", inPart -> useCaseTable(views.stream()
                .filter(view -> inPart.test(home(view))).toList()));
            if (section.isEmpty()) {
                return section;
            }
            final List<Section> pictures = new ArrayList<>();
            for (final UseCaseView view : views.stream().sorted(Comparator.comparing(view -> view.entry().name()))
                    .toList()) {
                diagram(DiagramKind.USE_CASE, view.entry().type()).flatMap(spec -> Section.sub(
                    unique(Section.anchorOf("use-case", view.entry().name())),
                    Text.of(TextKey.SUB_USE_CASE, view.entry().name()), List.of(new Block.DiagramRef(key(spec),
                        Text.of(TextKey.CAPTION_USE_CASE, view.entry().name()))), List.of()))
                    .ifPresent(pictures::add);
            }
            final Section built = section.get();
            final List<Section> subsections = new ArrayList<>(built.subsections());
            handovers().ifPresent(subsections::add);
            subsections.addAll(pictures);
            return Optional.of(new Section(built.id(), built.anchor(), built.title(), built.blocks(), subsections));
        }

        /**
         * The paths over tables to the channels: per path its handovers from the use cases that start it to the one
         * that sends, each use case linked to its picture.
         */
        private Optional<Section> handovers() {
            if (input.handovers().isEmpty()) {
                return Optional.empty();
            }
            final List<Block> blocks = new ArrayList<>();
            blocks.add(new Block.Paragraph(Text.of(TextKey.HANDOVERS_INTRO)));
            for (final HandoverDerivation.HandoverPath path : input.handovers().stream()
                    .sorted(Comparator.comparing(HandoverDerivation.HandoverPath::channel)
                        .thenComparing(path -> path.sender().name())).toList()) {
                blocks.add(new Block.Steps(Text.of(TextKey.HANDOVER_PATH, path.channel()), steps(path)));
            }
            return Section.sub(unique("handovers"), Text.of(TextKey.SUB_HANDOVERS), blocks, List.of());
        }

        /**
         * The steps of a path: the use cases that start it, each handover from the use case that adds the entries to
         * the one that reads them, and the use case that sends with the types written on the way.
         */
        private List<List<Cell>> steps(final HandoverDerivation.HandoverPath path) {
            final List<List<Cell>> steps = new ArrayList<>();
            final List<Cell> triggers = new ArrayList<>(List.of(Cell.of(TextKey.HANDOVER_TRIGGERS)));
            if (path.triggers().isEmpty()) {
                triggers.add(Cell.of(TextKey.HANDOVER_WITHOUT_TRIGGER));
            }
            for (int index = 0; index < path.triggers().size(); index++) {
                if (index > 0) {
                    triggers.add(Cell.of(", "));
                }
                triggers.add(useCase(path.triggers().get(index)));
            }
            steps.add(triggers);
            for (final HandoverDerivation.Handover handover : path.handovers().reversed()) {
                steps.add(List.of(useCase(handover.writer()), Cell.of(" → "), Cell.code(handover.table()),
                    Cell.of(" → "), useCase(handover.reader())));
            }
            final List<Cell> sending = new ArrayList<>(List.of(useCase(path.sender()), Cell.of(" → "),
                Cell.code(path.channel())));
            if (!path.messageTypes().isEmpty()) {
                sending.add(new Cell(Text.of(TextKey.HANDOVER_SERIALIZED, String.join(", ", path.messageTypes()
                    .stream().map(TypeRef::simpleName).toList())), false, null));
            }
            steps.add(sending);
            return steps;
        }

        /** A use case, linked to its picture on the page when there is one. */
        private Cell useCase(final EntryPoint entry) {
            return type(entry.type()).linked(diagram(DiagramKind.USE_CASE, entry.type()).isPresent()
                ? "#" + Section.anchorOf("use-case", entry.name()) : null);
        }

        /** The part a use case is shown under: that of its entry, else that of its implementation. */
        private TypeRef home(final UseCaseView view) {
            if (partOf(view.entry().type()).isPresent()) {
                return view.entry().type();
            }
            return view.participants().stream().filter(participant -> participant.layer() == ViewLayer.APPLICATION)
                .map(Participant::type).filter(type -> partOf(type).isPresent()).findFirst()
                .orElse(view.entry().type());
        }

        private List<Block> useCaseTable(final List<UseCaseView> views) {
            final List<List<Cell>> rows = new ArrayList<>();
            for (final UseCaseView view : views) {
                final TypeRef entry = view.entry().type();
                final List<TypeRef> implementations = view.participants().stream()
                    .filter(participant -> participant.layer() == ViewLayer.APPLICATION)
                    .map(Participant::type).filter(type -> implementsType(type, entry)).toList();
                final List<TypeRef> ports = view.participants().stream()
                    .filter(participant -> participant.layer() == ViewLayer.OUTBOUND_PORT).map(Participant::type)
                    .toList();
                final Optional<DiagramSpec> picture = diagram(DiagramKind.USE_CASE, entry);
                rows.add(List.of(type(entry).linked(picture.isPresent()
                        ? "#" + Section.anchorOf("use-case", view.entry().name()) : null),
                    type(view.input()), kind(view.kind()), types(implementations), types(ports),
                    endpoints(view.endpoints()), sequence(entry)));
            }
            sortByFirst(rows);
            return Block.Table.of(List.of(Text.of(TextKey.COL_USE_CASE), Text.of(TextKey.COL_INPUT),
                Text.of(TextKey.COL_KIND), Text.of(TextKey.COL_IMPLEMENTED_BY), Text.of(TextKey.COL_OUTBOUND_PORTS),
                Text.of(TextKey.COL_ENDPOINTS), Text.of(TextKey.LINK_SEQUENCE)), rows).stream().toList();
        }

        private List<Block> useCasesWithoutViews(final Predicate<TypeRef> inPart) {
            final SequenceEntries entries = new SequenceEntries(model);
            final List<List<Cell>> rows = new ArrayList<>();
            for (final TypeRef useCase : useCaseTypes()) {
                if (!inPart.test(useCase)) {
                    continue;
                }
                final List<TypeRef> implementations = model.types().values().stream()
                    .filter(info -> info.supertypes().contains(useCase)).map(TypeInfo::type).sorted().toList();
                rows.add(List.of(type(useCase), type(input(useCase)), kind(entries.reads(useCase) ? AccessKind.READ
                    : AccessKind.WRITE), types(implementations), Cell.of(""), Cell.of(""), sequence(useCase)));
            }
            sortByFirst(rows);
            return Block.Table.of(List.of(Text.of(TextKey.COL_USE_CASE), Text.of(TextKey.COL_INPUT),
                Text.of(TextKey.COL_KIND), Text.of(TextKey.COL_IMPLEMENTED_BY), Text.of(TextKey.COL_OUTBOUND_PORTS),
                Text.of(TextKey.COL_ENDPOINTS), Text.of(TextKey.LINK_SEQUENCE)), rows).stream().toList();
        }

        private List<TypeRef> useCaseTypes() {
            if (input.useCaseViews() != null) {
                return input.useCaseViews().stream().map(view -> view.entry().type()).distinct().toList();
            }
            return new SequenceEntries(model).useCases(true);
        }

        /** The input of a use case: the parameter of its first public method with one. */
        private TypeRef input(final TypeRef useCase) {
            final TypeInfo info = model.types().get(useCase);
            if (info == null) {
                return null;
            }
            return info.methods().stream().filter(MethodInfo::publicMethod)
                .filter(method -> method.parameterTypes().size() == 1).map(method -> method.parameterTypes().get(0))
                .filter(model.types()::containsKey).findFirst().orElse(null);
        }

        private boolean implementsType(final TypeRef type, final TypeRef entry) {
            final TypeInfo info = model.types().get(type);
            return type.equals(entry) || info != null && info.supertypes().contains(entry);
        }

        private static Cell kind(final AccessKind kind) {
            return switch (kind) {
                case READ -> Cell.of(TextKey.KIND_READING);
                case WRITE -> Cell.of(TextKey.KIND_WRITING);
                default -> Cell.of("");
            };
        }

        private Cell endpoints(final List<Endpoint> endpoints) {
            final List<String> names = new ArrayList<>();
            for (final Endpoint endpoint : endpoints.stream().sorted().toList()) {
                final String access = endpoint.access() == AccessKind.WRITE ? " (W)"
                    : endpoint.access() == AccessKind.READ && endpoint.kind() == EndpointKind.TABLE ? " (R)" : "";
                names.add(endpoint.name() + access);
            }
            return Cell.code(String.join(", ", names));
        }

        private Cell sequence(final TypeRef useCase) {
            return diagram(DiagramKind.SEQUENCE, useCase).map(spec -> Cell.of(TextKey.LINK_SEQUENCE)
                .linked("diagram:" + key(spec))).orElse(Cell.of(""));
        }

        // --- Ports and adapters --------------------------------------------------------------------------------

        Optional<Section> portsAndAdapters(final SectionId id) {
            final List<Section> subsections = new ArrayList<>();
            final List<List<Cell>> inbound = new ArrayList<>();
            for (final InboundAdapterInfo adapter : adapters.inbound()) {
                final String interfaces = adapter.apis().isEmpty() ? Objects.requireNonNullElse(adapter.typePath(), "")
                    : String.join(", ", adapter.apis().stream().map(this::name).toList());
                if (adapter.services().isEmpty()) {
                    inbound.add(List.of(Cell.of(""), type(adapter.type()), Cell.code(interfaces)));
                }
                adapter.services().stream().map(InboundAdapterInfo.ServiceCall::service).distinct().forEach(port ->
                    inbound.add(List.of(type(port), type(adapter.type()), Cell.code(interfaces))));
            }
            sortByFirst(inbound);
            final List<Block> inboundBlocks = new ArrayList<>();
            diagram(DiagramKind.ADAPTER_IN_OVERVIEW, null).ifPresent(spec -> inboundBlocks.add(new Block.DiagramRef(
                key(spec), Text.of(TextKey.CAPTION_ADAPTERS, spec.title()))));
            Block.Table.of(List.of(Text.of(TextKey.COL_PORT), Text.of(TextKey.COL_ADAPTER),
                Text.of(TextKey.COL_INTERFACE)), inbound).ifPresent(inboundBlocks::add);
            Section.sub(unique("inbound"), Text.of(TextKey.SUB_INBOUND), inboundBlocks,
                details(DiagramKind.ADAPTER_IN_DETAIL, "adapter-in")).ifPresent(subsections::add);

            final List<List<Cell>> outbound = new ArrayList<>();
            final Set<TypeRef> implemented = new TreeSet<>();
            for (final OutboundAdapterInfo adapter : adapters.outbound()) {
                for (final TypeRef port : adapter.ports()) {
                    implemented.add(port);
                    outbound.add(List.of(type(port), Cell.of(roleOf(port)), type(adapter.type()), target(adapter)));
                }
            }
            for (final TypeRef port : outboundPorts()) {
                if (!implemented.contains(port)) {
                    outbound.add(List.of(type(port), Cell.of(roleOf(port)), Cell.of(TextKey.NO_ADAPTER_FOUND),
                        Cell.of("")));
                }
            }
            sortByFirst(outbound);
            final List<Block> outboundBlocks = new ArrayList<>();
            diagram(DiagramKind.ADAPTER_OUT_OVERVIEW, null).ifPresent(spec -> outboundBlocks.add(
                new Block.DiagramRef(key(spec), Text.of(TextKey.CAPTION_ADAPTERS, spec.title()))));
            Block.Table.of(List.of(Text.of(TextKey.COL_PORT), Text.of(TextKey.COL_ROLE), Text.of(TextKey.COL_ADAPTER),
                Text.of(TextKey.COL_TARGET)), outbound).ifPresent(outboundBlocks::add);
            Section.sub(unique("outbound"), Text.of(TextKey.SUB_OUTBOUND), outboundBlocks,
                details(DiagramKind.ADAPTER_OUT_DETAIL, "adapter-out")).ifPresent(subsections::add);
            return Section.of(id, List.of(), subsections);
        }

        /**
         * The diagrams of the single adapters of a kind, each as a subsection with its heading and its picture, sorted
         * by title, as for the aggregates: every page shows them in their section, and the picture links to the page of
         * the diagram.
         */
        private List<Section> details(final DiagramKind kind, final String prefix) {
            final List<Section> details = new ArrayList<>();
            input.diagrams().stream().filter(spec -> spec.kind() == kind)
                .sorted(Comparator.comparing(DiagramSpec::title).thenComparing(DiagramSpec::id))
                .forEach(spec -> Section.sub(unique(Section.anchorOf(prefix, spec.title())),
                    Text.of(TextKey.SUB_ADAPTER, spec.title()), List.of(new Block.DiagramRef(key(spec),
                        Text.of(TextKey.CAPTION_ADAPTER, spec.title()))), List.of()).ifPresent(details::add));
            return details;
        }

        private List<TypeRef> outboundPorts() {
            final Set<TypeRef> ports = new TreeSet<>();
            for (final Role role : OUTBOUND_PORTS) {
                ports.addAll(model.typesWithRole(role));
            }
            ports.removeIf(port -> model.types().get(port) != null
                && model.types().get(port).kind() != de.kimmlingen.dddlens.domain.model.TypeKind.INTERFACE);
            return List.copyOf(ports);
        }

        private String roleOf(final TypeRef type) {
            return model.rolesOf(type).dddRole().or(() -> model.rolesOf(type).hexagonalRole())
                .map(role -> roleName(role.role())).orElse("");
        }

        /** Where an outbound adapter leads: tables of its entities, else its clients, else its channels. */
        private Cell target(final OutboundAdapterInfo adapter) {
            final Set<String> tables = new TreeSet<>();
            for (final TypeRef entity : adapter.entities()) {
                adapters.entity(entity).map(PersistenceEntity::table).filter(Objects::nonNull).ifPresent(tables::add);
            }
            if (!tables.isEmpty()) {
                return new Cell(Text.of(TextKey.TABLES, String.join(", ", tables)), false, null);
            }
            final List<String> clients = adapter.collaborators().stream()
                .filter(OutboundAdapterInfo.ClientUse.class::isInstance).map(OutboundAdapterInfo.ClientUse.class::cast)
                .map(client -> client.target() != null ? client.target() : client.name() != null ? client.name()
                    : client.client().simpleName())
                .distinct().sorted().toList();
            if (!clients.isEmpty()) {
                return Cell.of(String.join(", ", clients));
            }
            final List<String> channels = adapters.sent().stream()
                .filter(channel -> channel.type().equals(adapter.type())).map(MessageChannel::name)
                .filter(Objects::nonNull).distinct().sorted().toList();
            return channels.isEmpty() ? Cell.of("") : new Cell(Text.of(TextKey.CHANNEL, String.join(", ", channels)),
                false, null);
        }

        // --- Interfaces ----------------------------------------------------------------------------------------

        Optional<Section> interfaces(final SectionId id) {
            final List<Section> subsections = new ArrayList<>();
            final List<InboundAdapterInfo> offering = adapters.inbound().stream()
                .filter(adapter -> adapter.endpoints().stream().anyMatch(operation -> operation.http() != null)
                    || !adapter.apis().isEmpty() && !adapter.endpoints().isEmpty())
                .sorted(Comparator.comparing(adapter -> interfaceName(adapter))).toList();
            for (final InboundAdapterInfo adapter : offering) {
                final List<List<Cell>> rows = new ArrayList<>();
                for (final Operation operation : adapter.endpoints()) {
                    rows.add(List.of(Cell.code(operation.name()), Cell.of(operation.http() == null ? null
                        : operation.http().method()), Cell.code(operation.http() == null ? null
                        : operation.http().path())));
                }
                sortByFirst(rows);
                Block.Table.of(List.of(Text.of(TextKey.COL_OPERATION), Text.of(TextKey.COL_METHOD),
                    Text.of(TextKey.COL_PATH)), rows).flatMap(table -> Section.sub(unique(Section.anchorOf(
                        "interface", interfaceName(adapter))), Text.of(TextKey.SUB_OFFERED, interfaceName(adapter)),
                        List.of(table), List.of())).ifPresent(subsections::add);
            }
            final List<List<Cell>> used = new ArrayList<>();
            for (final OutboundAdapterInfo adapter : adapters.outbound()) {
                adapter.collaborators().stream().filter(OutboundAdapterInfo.ClientUse.class::isInstance)
                    .map(OutboundAdapterInfo.ClientUse.class::cast).forEach(client -> used.add(List.of(
                        type(client.client()), type(adapter.type()), client.target() != null ? Cell.of(client.target())
                            : client.name() != null ? Cell.of(client.name()) : Cell.of(TextKey.UNKNOWN))));
            }
            sortByFirst(used);
            Block.Table.of(List.of(Text.of(TextKey.COL_CLIENT), Text.of(TextKey.COL_ADAPTER),
                Text.of(TextKey.COL_COUNTERPART)), used).flatMap(table -> Section.sub(unique("used"),
                    Text.of(TextKey.SUB_USED), List.of(table), List.of())).ifPresent(subsections::add);
            final List<List<Cell>> channels = new ArrayList<>();
            for (final MessageChannel channel : adapters.channels()) {
                channels.add(List.of(Cell.code(channel.name() == null ? "" : channel.name()),
                    Cell.of(channel.technology().label()), Cell.of(channel.flow() == MessageChannel.Flow.IN
                        ? TextKey.RECEIVED : TextKey.SENT), type(channel.type())));
            }
            sortByFirst(channels);
            Block.Table.of(List.of(Text.of(TextKey.COL_CHANNEL), Text.of(TextKey.COL_TECHNOLOGY),
                Text.of(TextKey.COL_DIRECTION), Text.of(TextKey.COL_TYPE)), channels).flatMap(table ->
                    Section.sub(unique("channels"), Text.of(TextKey.SUB_CHANNELS), List.of(table), List.of()))
                .ifPresent(subsections::add);
            if (input.unused() != null) {
                final List<List<Cell>> unused = new ArrayList<>();
                final List<Block> notices = new ArrayList<>();
                for (final UnusedInterface entry : input.unused()) {
                    unused.add(List.of(Cell.code(shortName(entry.name())), entry.certainty()
                        == UnusedInterface.Certainty.CONSUMER_UNDETERMINED ? Cell.of(TextKey.CONSUMER_UNDETERMINED)
                        : Cell.of("")));
                }
                sortByFirst(unused);
                Block.Table.of(List.of(Text.of(TextKey.COL_INTERFACE), Text.of(TextKey.COL_STATE)), unused)
                    .ifPresent(notices::add);
                Section.sub(unique("without-consumer"), Text.of(TextKey.SUB_WITHOUT_CONSUMER), notices, List.of())
                    .ifPresent(subsections::add);
            }
            return Section.of(id, List.of(), subsections);
        }

        private String interfaceName(final InboundAdapterInfo adapter) {
            return adapter.apis().isEmpty() ? adapter.type().simpleName() : adapter.apis().get(0).simpleName();
        }

        private String shortName(final String name) {
            return input.basePackage() != null && name.startsWith(input.basePackage() + ".")
                ? name.substring(input.basePackage().length() + 1) : name;
        }

        // --- Processes -----------------------------------------------------------------------------------------

        Optional<Section> processes(final SectionId id) {
            return ProcessSection.build(id, model.processes(), anchors::add, this::useCasesOf).flatMap(subsections ->
                Section.of(id, List.of(new Block.Paragraph(Text.of(TextKey.PROCESSES_INTRO))), subsections));
        }

        /**
         * The use cases a performer of a step leads to: itself if it is one, else those it calls as inbound adapter.
         */
        private List<ProcessSection.UseCaseLink> useCasesOf(final String performer) {
            final List<TypeRef> useCases = useCaseTypes();
            final TypeRef type = TypeRef.of(performer);
            final List<TypeRef> reached = useCases.contains(type) ? List.of(type) : model.adapters() == null
                ? List.of() : model.adapters().inbound().stream().filter(inbound -> inbound.type().equals(type))
                    .flatMap(inbound -> inbound.services().stream()).map(InboundAdapterInfo.ServiceCall::service)
                    .filter(useCases::contains).distinct().toList();
            return reached.stream().map(useCase -> new ProcessSection.UseCaseLink(useCase.simpleName(),
                diagram(DiagramKind.USE_CASE, useCase).isPresent()
                    ? "#" + Section.anchorOf("use-case", useCase.simpleName()) : null, diagram(DiagramKind.SEQUENCE,
                        useCase).map(spec -> "diagram:" + key(spec)).orElse(null))).toList();
        }

        // --- Persistence ---------------------------------------------------------------------------------------

        Optional<Section> persistence(final SectionId id) {
            return perPart(id, "part-persistence", this::persistenceBlocks);
        }

        private List<Block> persistenceBlocks(final Predicate<TypeRef> inPart) {
            final List<Block> blocks = new ArrayList<>();
            final Map<TypeRef, TypeRef> aggregateOfEntity = aggregatesOfEntities();
            final List<List<Cell>> rows = new ArrayList<>();
            for (final PersistenceEntity entity : adapters.entities()) {
                final TypeRef aggregate = aggregateOfEntity.get(entity.type());
                if (entity.table() == null || !inPart.test(aggregate == null ? entity.type() : aggregate)) {
                    continue;
                }
                rows.add(List.of(Cell.code(entity.table()), type(entity.type()), type(aggregate)));
            }
            sortByFirst(rows);
            Block.Table.of(List.of(Text.of(TextKey.COL_TABLE), Text.of(TextKey.COL_PERSISTENCE_TYPE),
                Text.of(TextKey.COL_AGGREGATE)), rows).ifPresent(blocks::add);
            if (inPart.test(null)) {
                final List<List<Cell>> keys = new ArrayList<>();
                adapters.foreignKeys().forEach(key -> keys.add(List.of(Cell.code(key.baseTable()),
                    Cell.code(key.referencedTable()))));
                sortByFirst(keys);
                if (!keys.isEmpty()) {
                    blocks.add(new Block.Paragraph(Text.of(TextKey.SUB_FOREIGN_KEYS)));
                    blocks.add(new Block.Table(List.of(Text.of(TextKey.COL_FROM), Text.of(TextKey.COL_TO)), keys));
                }
                if (rows.isEmpty() && adapters.entities().isEmpty() && adapters.database() != null
                    && !adapters.database().access().isEmpty()) {
                    blocks.add(new Block.Notice(Text.of(TextKey.DATABASE_TABLES_UNKNOWN, String.join(", ",
                        adapters.database().access().stream().map(access -> access.name().toLowerCase(Locale.ROOT)
                            .replace('_', '-')).toList()))));
                }
            }
            return blocks;
        }

        /** The aggregate of each entity: through the repository ports its adapter implements. */
        private Map<TypeRef, TypeRef> aggregatesOfEntities() {
            final Map<TypeRef, TypeRef> result = new LinkedHashMap<>();
            for (final OutboundAdapterInfo adapter : adapters.outbound()) {
                for (final TypeRef port : adapter.ports()) {
                    model.rolesOf(port).dddRole().filter(role -> role.role() == Role.REPOSITORY)
                        .map(role -> role.details().aggregate()).ifPresent(aggregate -> adapter.entities()
                            .forEach(entity -> result.putIfAbsent(entity, aggregate)));
                }
            }
            return result;
        }

        // --- Findings ------------------------------------------------------------------------------------------

        Optional<Section> findings(final SectionId id) {
            final List<List<Cell>> rows = new ArrayList<>();
            for (final Finding finding : model.findings().stream().sorted().toList()) {
                rows.add(List.of(Cell.of(switch (finding.severity()) {
                    case ERROR -> TextKey.SEVERITY_ERROR;
                    case WARNING -> TextKey.SEVERITY_WARNING;
                    default -> TextKey.SEVERITY_INFO;
                }), Cell.code(finding.category().code()), type(finding.type()), Cell.of(withoutCode(finding))));
            }
            return Block.Table.of(List.of(Text.of(TextKey.COL_SEVERITY), Text.of(TextKey.COL_CODE),
                Text.of(TextKey.COL_TYPE), Text.of(TextKey.COL_MESSAGE)), rows)
                .flatMap(table -> Section.of(id, List.of(table), List.of()));
        }

        /** The message of a finding without its code, which has a column of its own. */
        private static String withoutCode(final Finding finding) {
            final String message = finding.message();
            final String code = finding.category().code() + " ";
            return message.startsWith(code) ? message.substring(code.length()) : message;
        }

        // --- Helpers -------------------------------------------------------------------------------------------

        private Optional<DiagramSpec> diagram(final DiagramKind kind, final TypeRef focus) {
            return input.diagrams().stream().filter(spec -> spec.kind() == kind)
                .filter(spec -> focus == null || !spec.focus().isEmpty() && spec.focus().get(0).equals(focus))
                .findFirst();
        }

        private static String key(final DiagramSpec spec) {
            return spec.kind().name() + ":" + spec.id();
        }

        private String unique(final String anchor) {
            String candidate = anchor;
            int index = 2;
            while (!anchors.add(candidate)) {
                candidate = anchor + "-" + index++;
            }
            return candidate;
        }

        private Cell type(final TypeRef type) {
            return type == null ? Cell.of("") : Cell.code(name(type));
        }

        private Cell types(final List<TypeRef> types) {
            return Cell.code(String.join(", ", types.stream().sorted().map(this::name).toList()));
        }

        private String name(final TypeRef type) {
            return shortName(type.qualifiedName());
        }

        private static List<TypeRef> sorted(final List<TypeRef> types) {
            return types.stream().sorted().toList();
        }

        private static void sortByFirst(final List<List<Cell>> rows) {
            rows.sort(Comparator.comparing((List<Cell> row) -> sortKey(row.get(0)))
                .thenComparing(row -> row.size() > 1 ? sortKey(row.get(1)) : ""));
        }

        private static String sortKey(final Cell cell) {
            return cell.text().literal() != null ? cell.text().literal() : cell.text().key().name();
        }

        static String roleName(final Role role) {
            final String words = role.name().toLowerCase(Locale.ROOT).replace('_', ' ');
            return Character.toUpperCase(words.charAt(0)) + words.substring(1);
        }
    }
}
