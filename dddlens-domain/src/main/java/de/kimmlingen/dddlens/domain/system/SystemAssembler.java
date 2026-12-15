package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.ConceptualDependency;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.documentation.UnusedInterface;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.OperationMatch;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Puts the system overview together from the models of the applications and the declarations of the workspace file:
 * <ol>
 * <li>Declared relationships connect clients and external systems with their targets.</li>
 * <li>Every other client is matched by HTTP method and path with the interfaces the other applications offer.</li>
 * <li>Per pair of participants, the declared kind of the relationship applies, or else the kind the rules suggest
 * unanimously.</li>
 * </ol>
 * Whatever cannot be connected becomes a finding instead of being left out.
 */
public final class SystemAssembler {

    private final List<RelationKindRule> rules;

    /**
     * Creates the assembler.
     *
     * @param rules rules that suggest kinds of relationships, in the order they are asked
     */
    public SystemAssembler(final List<RelationKindRule> rules) {
        this.rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
    }

    /**
     * Assembles the system.
     *
     * @param workspace the workspace with all applications, external systems and declarations
     * @param inputs    what is known about the applications; an application without input counts as not analysed
     * @return the system
     */
    public SystemModel assemble(final Workspace workspace, final Collection<ApplicationInput> inputs) {
        return assemble(workspace, inputs, Map.of());
    }

    /**
     * Assembles the system with the contracts the workspace lists for its applications: the channels of the code are
     * assigned to the channels of the contracts, and contract channels and messages nobody uses are reported.
     *
     * @param workspace      the workspace with all applications, external systems and declarations
     * @param inputs         what is known about the applications; an application without input counts as not
     *                       analysed
     * @param specifications the descriptions read, by the application whose workspace entry lists them
     * @return the system
     */
    public SystemModel assemble(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final Map<String, List<ApiSpecification>> specifications) {
        return assemble(workspace, inputs, specifications, ClientSpecifications.of(specifications == null ? List.of()
            : specifications.values().stream().flatMap(List::stream).toList()));
    }

    /**
     * Assembles the system with the contracts the workspace lists for its applications and the specifications that
     * give clients whose generated interface is missing their operations.
     *
     * @param workspace      the workspace with all applications, external systems and declarations
     * @param inputs         what is known about the applications; an application without input counts as not
     *                       analysed
     * @param specifications the descriptions read, by the application whose workspace entry lists them
     * @param completing     the specifications for clients whose generated interface is missing, by precedence;
     *                       {@code null} for none
     * @return the system
     */
    public SystemModel assemble(final Workspace workspace, final Collection<ApplicationInput> inputs,
            final Map<String, List<ApiSpecification>> specifications, final ClientSpecifications completing) {
        return new Assembly(workspace, inputs, specifications == null ? Map.of() : specifications,
            completing == null ? ClientSpecifications.NONE : completing).run();
    }

    /**
     * State of one assembly.
     */
    private final class Assembly {

        private final Map<String, List<ApiSpecification>> specifications;
        private final Workspace workspace;
        private final Map<String, ApplicationInput> inputs = new LinkedHashMap<>();
        private final Map<String, List<OfferedInterface>> offered = new TreeMap<>();
        private final Map<String, List<UsedInterface>> clients = new TreeMap<>();
        private final List<InterfaceRelation> relations = new ArrayList<>();
        private final List<SystemFinding> findings = new ArrayList<>();
        private final Set<String> declaredClients = new HashSet<>();
        private final Map<String, ExternalSystem> partners = new TreeMap<>();
        /** Per application the clients whose operations come from a specification, with its name. */
        private final Map<String, Map<String, String>> completedFrom = new LinkedHashMap<>();

        /** The specifications that can complete a client, by precedence. */
        private final ClientSpecifications completing;

        Assembly(final Workspace workspace, final Collection<ApplicationInput> given,
                final Map<String, List<ApiSpecification>> specifications, final ClientSpecifications completing) {
            this.workspace = Objects.requireNonNull(workspace, "workspace");
            this.specifications = specifications;
            this.completing = completing;
            final Map<String, ApplicationInput> byName = new LinkedHashMap<>();
            given.forEach(input -> byName.put(input.name(), input));
            for (final Application application : workspace.applications()) {
                final ApplicationInput input = byName.getOrDefault(application.name(),
                    ApplicationInput.notAnalysed(application.name(), "not part of this run"));
                inputs.put(application.name(), input);
                offered.put(application.name(), input.offered());
                clients.put(application.name(), input.clients());
            }
        }

        SystemModel run() {
            inputs.values().stream().filter(ApplicationInput::analysed).forEach(this::completeClients);
            workspace.relations().forEach(this::declare);
            inputs.values().stream().filter(ApplicationInput::analysed).forEach(input -> clients.get(input.name())
                .forEach(this::derive));
            final List<ContextRelation> context = contextRelations();
            final List<InterfaceRelation> anchored = relations.stream().map(this::anchor).toList();
            final List<SystemParticipant> participants = new ArrayList<>();
            inputs.values().forEach(input -> {
                final Classification classification = workspace.application(input.name()).classification();
                final boolean framed = boundedContexts(input);
                final List<BoundedContext> contexts = framed ? input.model().partitioning().assignments()
                    .partitions().stream().map(partition -> new BoundedContext(partition.name(), partition.common(),
                        partition.effectiveClassification(classification), false)).toList() : null;
                final DatabaseUse database = database(input);
                participants.add(new ApplicationParticipant(input.name(), input.failure(), offered.get(input.name()),
                    clients.get(input.name()), classification, contexts,
                    framed ? input.model().partitioning().relations() : null, channels(input), database)
                    .withHandoverPaths(input.handoverPaths()).withConfiguration(input.analysed()
                        ? input.model().adapters().configuration() : List.of()));
                if (database != null) {
                    participants.add(new ExternalParticipant(new ExternalSystem(input.name()
                        + ApplicationParticipant.DATABASE_SUFFIX, ExternalSystem.Kind.DATABASE,
                        "found in the code: " + database.accessText())));
                }
            });
            workspace.externalSystems().forEach(external -> participants.add(new ExternalParticipant(external)));
            partners.values().forEach(external -> participants.add(new ExternalParticipant(external)));
            anchored.stream().filter(relation -> plannedSystem(relation.to().participant())
                || plannedSystem(relation.from().participant())).forEach(relation -> findings.add(SystemFinding.of(
                    Category.PLANNED_SYSTEM_CONNECTED, relation.from().participant(), relation.to().participant(),
                    relation.from().participant() + " and " + relation.to().participant() + " are connected, but "
                        + (plannedSystem(relation.to().participant()) ? relation.to() : relation.from())
                            .participant() + " is only planned")));
            final List<ConceptualRelation> conceptual = conceptualRelations();
            final boolean strict = workspace.system().strict();
            final SystemContracts contracts = contracts();
            final List<ChannelRelation> channelRelations = channelRelations(contracts);
            new UnusedInterfaces().find(new SystemModel(participants, anchored, context, null, conceptual,
                channelRelations)).forEach(unused -> findings.add(SystemFinding.of(Category.INTERFACE_WITHOUT_CONSUMER,
                    unused.application(), unused.name(), unused.application() + " offers " + unused.name()
                        + (unused.certainty() == UnusedInterface.Certainty.CONSUMER_UNDETERMINED
                            ? ", but its consumer is undetermined" : ", but no relation of the system reaches it"))));
            final Map<String, ArchitectureModel> models = new LinkedHashMap<>();
            inputs.forEach((name, input) -> models.put(name, input.model()));
            return new SystemModel(participants, anchored, context,
                findings.stream().map(finding -> finding.inMode(strict)).toList(), conceptual, channelRelations,
                null, contracts, ProcessLinks.of(models, anchored, (application, sent) -> receivers(application, sent,
                    contracts)), null, null);
        }

        // ------------------------------------------------------------------------------------- generated clients

        /**
         * Gives the clients whose generated supertype is missing, e.g. read from the sources without the build, the
         * operations of the specifications: a generator names the interface of an operation after its tag with the
         * suffix {@code Api} and the method after its identifier. The specifications are asked by precedence: those
         * the workspace entry consumes, those the component in the catalogue consumes, then all known ones; the first
         * level with operations for the interface decides. If several specifications of that level have operations
         * for it, the one with operations for the missing supertypes of all clients of the application is taken, as
         * one run of a generator makes the interfaces of one specification; otherwise none is taken.
         */
        private void completeClients(final ApplicationInput input) {
            final Map<String, String> sources = new LinkedHashMap<>();
            final Set<String> allMissing = new TreeSet<>();
            input.model().adapters().unresolved().stream().filter(unresolved -> unresolved.reason()
                == UnresolvedInterface.Reason.MISSING_SUPERTYPE && unresolved.missingType() != null
                && clients.get(input.name()).stream().anyMatch(client -> client.client().equals(unresolved.type())
                    && !client.hasEndpoints())).forEach(unresolved -> allMissing.add(simpleName(unresolved)));
            for (final UnresolvedInterface unresolved : input.model().adapters().unresolved()) {
                if (unresolved.reason() != UnresolvedInterface.Reason.MISSING_SUPERTYPE
                    || unresolved.missingType() == null) {
                    continue;
                }
                if (clients.get(input.name()).stream().noneMatch(client -> client.client().equals(unresolved.type())
                    && !client.hasEndpoints())) {
                    // e.g. an inbound adapter implementing a generated interface, or a client with operations
                    continue;
                }
                final String missing = simpleName(unresolved);
                final Map<String, List<Operation>> bySpecification = new LinkedHashMap<>();
                for (final List<ApiSpecification> level : completing.levels(input.name())) {
                    bySpecification.putAll(operations(level, missing, allMissing));
                    if (!bySpecification.isEmpty()) {
                        break;
                    }
                }
                if (bySpecification.size() > 1) {
                    findings.add(SystemFinding.of(Category.CONTRACT_AMBIGUOUS, input.name(),
                        unresolved.type().qualifiedName(), "the operations of " + missing + ", the missing supertype"
                            + " of " + unresolved.type().simpleName() + ", come from several specifications ("
                            + String.join(", ", bySpecification.keySet()) + "); none is taken"));
                    continue;
                }
                if (bySpecification.isEmpty()) {
                    continue;
                }
                final Map.Entry<String, List<Operation>> found = bySpecification.entrySet().iterator().next();
                final List<UsedInterface> own = new ArrayList<>(clients.get(input.name()));
                for (int index = 0; index < own.size(); index++) {
                    final UsedInterface client = own.get(index);
                    if (client.client().equals(unresolved.type()) && !client.hasEndpoints()) {
                        own.set(index, new UsedInterface(client.application(), client.client(), client.adapter(),
                            found.getValue(),
                            client.models(), client.target(), client.name(), client.resilience(),
                            client.configKey()));
                        sources.put(unresolved.type().qualifiedName(), found.getKey());
                    }
                }
                clients.put(input.name(), own);
            }
            completedFrom.put(input.name(), sources);
        }

        /**
         * The operations of one level of specifications for a missing interface, by specification; of several, only
         * the one that has operations for all missing interfaces of the application if there is exactly one.
         */
        private static Map<String, List<Operation>> operations(final List<ApiSpecification> level,
                final String missing, final Set<String> allMissing) {
            // one specification per name, in the order given
            final Map<String, ApiSpecification> candidates = new LinkedHashMap<>();
            level.forEach(specification -> candidates.putIfAbsent(specification.name(), specification));
            // the paths without the path of the server, as the endpoints of the providers name them
            final Map<String, List<Operation>> bySpecification = new LinkedHashMap<>();
            candidates.values().forEach(specification -> specification.operations().stream()
                .filter(operation -> operation.operationId() != null && operation.taggedFor(missing))
                .forEach(operation -> bySpecification.computeIfAbsent(specification.name(), key -> new ArrayList<>())
                    .add(new Operation(operation.operationId(), "?", List.of(), new HttpEndpoint(operation.verb(), "",
                        specification.withoutBase(operation))))));
            if (bySpecification.size() > 1) {
                final List<String> covering = bySpecification.keySet().stream().filter(name -> allMissing.stream()
                    .allMatch(type -> candidates.get(name).operations().stream().anyMatch(operation ->
                        operation.operationId() != null && operation.taggedFor(type)))).toList();
                if (covering.size() == 1) {
                    bySpecification.keySet().retainAll(covering);
                }
            }
            return bySpecification;
        }

        /** The simple name of the missing supertype, e.g. {@code OrdersApi}. */
        private static String simpleName(final UnresolvedInterface unresolved) {
            return unresolved.missingType().substring(unresolved.missingType().lastIndexOf('.') + 1);
        }

        // -------------------------------------------------------------------------------------------- contracts

        /**
         * Assigns the channels of the analysed applications to the contract channels and reports what reading the
         * contracts found and what of them nobody uses.
         */
        private SystemContracts contracts() {
            if (specifications.values().stream().allMatch(List::isEmpty)) {
                return SystemContracts.NONE;
            }
            specifications.forEach((application, list) -> list.forEach(specification -> specification.findings()
                .forEach(finding -> findings.add(SystemFinding.of(Category.CONTRACT_PROBLEM, application,
                    specification.source(), finding.message())))));
            final ChannelAssignmentService service = new ChannelAssignmentService();
            final List<ChannelAssignment> assignments = new ArrayList<>();
            final List<ChannelChoice> choices = new ArrayList<>();
            final Map<String, List<MessageChannel>> channelsByApplication = new TreeMap<>();
            for (final ApplicationInput input : inputs.values()) {
                if (!input.analysed()) {
                    continue;
                }
                final Map<String, String> declared = new LinkedHashMap<>();
                workspace.contracts(input.name()).channels()
                    .forEach(declaration -> declared.put(declaration.key(), declaration.contract()));
                final List<MessageChannel> channels = input.model().adapters().channels();
                channelsByApplication.put(input.name(), channels);
                final ChannelAssignmentService.Result result = service.assign(input.name(), channels,
                    specifications, declared);
                assignments.addAll(result.assignments());
                findings.addAll(result.findings());
                choices.addAll(result.choices());
            }
            final SystemContracts contracts = new SystemContracts(specifications, completing.declared(), assignments,
                choices);
            unused(contracts, channelsByApplication);
            return contracts;
        }

        /**
         * Contract channels no application and no external system uses, and messages of used contract channels no
         * type of the code carries, where the code shows types at all.
         */
        private void unused(final SystemContracts contracts, final Map<String, List<MessageChannel>> channels) {
            final Set<String> usedByExternal = new HashSet<>();
            workspace.externalSystems().forEach(external -> Stream.concat(external.sends().stream(),
                external.receives().stream()).forEach(use -> usedByExternal.add(use.channel())));
            for (final ApiSpecification specification : contracts.distinct()) {
                final String owner = specifications.entrySet().stream().filter(entry -> entry.getValue().stream()
                    .anyMatch(spec -> spec.name().equals(specification.name()))).map(Map.Entry::getKey)
                    .findFirst().orElse("");
                for (final ContractChannel channel : specification.channels()) {
                    final List<ChannelAssignment> using = contracts.assignments().stream()
                        .filter(assignment -> assignment.specification().equals(specification.name())
                            && assignment.contractChannel().equals(channel.name())).toList();
                    if (using.isEmpty() && !usedByExternal.contains(channel.name())) {
                        findings.add(SystemFinding.of(Category.CONTRACT_CHANNEL_UNUSED, owner,
                            specification.name() + "#" + channel.name(), "the contract channel " + channel.name()
                                + " of " + specification.name() + " is used by no application and no external"
                                + " system"));
                        continue;
                    }
                    final List<TypeRef> types = using.stream().flatMap(assignment -> channels
                        .getOrDefault(assignment.application(), List.of()).stream()
                        .filter(code -> assignment.channel().equals(code.name())))
                        .flatMap(code -> code.messageTypes().stream()).distinct().toList();
                    if (types.isEmpty()) {
                        continue;
                    }
                    for (final ContractMessage message : channel.messages()) {
                        if (types.stream().noneMatch(type -> message.carriedBy(type.simpleName()))) {
                            findings.add(SystemFinding.of(Category.CONTRACT_MESSAGE_UNUSED, owner,
                                specification.name() + "#" + channel.name() + "#" + message.name(),
                                "the message " + message.name() + " of contract channel " + channel.name()
                                    + " is sent or received by no type of the code"));
                        }
                    }
                }
            }
        }

        // --------------------------------------------------------------------------------------------- channels

        /**
         * Channels of an application; those without name are reported, because they connect nothing.
         */
        private List<MessageChannel> channels(final ApplicationInput input) {
            if (!input.analysed()) {
                return List.of();
            }
            input.model().adapters().unresolved().forEach(unresolved -> findings.add(SystemFinding.of(
                Category.INTERFACE_UNRESOLVED, input.name(), unresolved.type().qualifiedName(),
                (unresolved.reason() == UnresolvedInterface.Reason.MISSING_SUPERTYPE
                    ? unresolved.type().simpleName() + " implements the missing type " + unresolved.missingType()
                        + "; its interface cannot be recognised - add the artifact of "
                        + unresolved.missingType() + " to the class path"
                    : "the interface of " + unresolved.type().simpleName() + " is not recognised: "
                        + unresolved.missingType() + " is missing in the sources")
                    + Optional.ofNullable(completedFrom.getOrDefault(input.name(), Map.of())
                        .get(unresolved.type().qualifiedName())).map(specification -> "; its operations are taken"
                            + " from the specification " + specification).orElse(""))));
            final List<MessageChannel> channels = input.model().adapters().channels();
            channels.stream().filter(channel -> !channel.named()).forEach(channel -> findings.add(SystemFinding.of(
                Category.CHANNEL_UNNAMED, input.name(), channel.location(), "the " + channel.technology().label()
                    + " channel " + (channel.flow() == MessageChannel.Flow.IN ? "received by " : "sent to by ")
                    + channel.location() + " has no name in the code; it connects nothing")));
            return channels;
        }

        /**
         * Connections over named channels: over the contract channels they are assigned to, with the external
         * systems the workspace lets send or receive there, and else over the same name; not between two
         * participants the workspace file declares a relationship between.
         */
        private List<ChannelRelation> channelRelations(final SystemContracts contracts) {
            final Map<String, List<MessageChannel>> channels = new TreeMap<>();
            for (final ApplicationInput input : inputs.values()) {
                if (input.analysed()) {
                    channels.put(input.name(), input.model().adapters().channels());
                }
            }
            final ChannelRelations.Result result = new ChannelRelations().connect(channels, contracts,
                workspace.externalSystems(), this::declaredBetween);
            findings.addAll(result.findings());
            return result.relations();
        }

        /**
         * The participants receiving what an application sends on some of its channels, connected the same way as the
         * channels of the system: over contract channels, the workspace and names.
         */
        private Set<String> receivers(final String application, final List<MessageChannel> sent,
                final SystemContracts contracts) {
            final Map<String, List<MessageChannel>> channels = new TreeMap<>();
            for (final ApplicationInput input : inputs.values()) {
                if (input.analysed() && !input.name().equals(application)) {
                    channels.put(input.name(), input.model().adapters().channels().stream()
                        .filter(channel -> channel.flow() != MessageChannel.Flow.OUT).toList());
                }
            }
            channels.put(application, sent);
            final Set<String> receivers = new TreeSet<>();
            new ChannelRelations().connect(channels, contracts, workspace.externalSystems(), this::declaredBetween)
                .relations().stream().filter(relation -> relation.from().equals(application))
                .forEach(relation -> receivers.add(relation.to()));
            return receivers;
        }

        private boolean declaredBetween(final String first, final String second) {
            return workspace.relations().stream().anyMatch(relation -> relation.from().equals(first)
                && relation.to().equals(second) || relation.from().equals(second) && relation.to().equals(first));
        }

        // --------------------------------------------------------------------------------------------- database

        /**
         * The database found in the code of an application, unless the workspace file declares a database the
         * application is related to, or another participant already carries the name.
         */
        private DatabaseUse database(final ApplicationInput input) {
            if (!input.analysed() || input.model().adapters().database() == null) {
                return null;
            }
            final String name = input.name() + ApplicationParticipant.DATABASE_SUFFIX;
            final boolean declared = workspace.externalSystems().stream()
                .filter(external -> external.kind() == ExternalSystem.Kind.DATABASE)
                .anyMatch(external -> declaredBetween(input.name(), external.name()));
            if (declared || workspace.external(name) != null || workspace.application(name) != null) {
                return null;
            }
            return input.model().adapters().database();
        }

        // ------------------------------------------------------------------------------------- bounded contexts

        /**
         * Whether the parts of an application are bounded contexts of the system: only for the kind bounded-context
         * with more than one declared part.
         */
        private boolean boundedContexts(final ApplicationInput input) {
            return input.analysed() && input.model().partitioning().declared()
                && input.model().partitioning().assignments().kind() == PartitionKind.BOUNDED_CONTEXT
                && input.model().partitioning().assignments().partitions().size() > 1;
        }

        /**
         * Lets a connection start at the bounded context of the client and end at the bounded context of the
         * interface, where each can be determined unambiguously; otherwise at the application.
         */
        private InterfaceRelation anchor(final InterfaceRelation relation) {
            return new InterfaceRelation(relation.from().at(clientContext(relation.from())),
                relation.to().at(interfaceContext(relation.to())), relation.source());
        }

        private String clientContext(final End end) {
            final ApplicationInput input = inputs.get(end.participant());
            if (input == null || end.type() == null || !boundedContexts(input)) {
                return null;
            }
            final Set<String> contexts = new TreeSet<>();
            clients.get(end.participant()).stream().filter(client -> client.client().equals(end.type()))
                .forEach(client -> input.model().adapters().outbound().stream()
                    .filter(adapter -> adapter.type().equals(client.adapter()))
                    .forEach(adapter -> adapter.ports().forEach(port -> input.model().partitioning().assignments()
                        .partitionOf(port).ifPresent(contexts::add))));
            return contexts.size() == 1 ? contexts.iterator().next() : null;
        }

        private String interfaceContext(final End end) {
            final ApplicationInput input = inputs.get(end.participant());
            if (input == null || end.type() == null || !boundedContexts(input)) {
                return null;
            }
            final Set<String> contexts = new TreeSet<>();
            offered.get(end.participant()).stream().filter(api -> api.type().equals(end.type()))
                .forEach(api -> input.model().adapters().inbound().stream()
                    .filter(adapter -> adapter.type().equals(api.adapter()))
                    .forEach(adapter -> adapter.services().forEach(call -> input.model().partitioning()
                        .assignments().partitionOf(call.service()).ifPresent(contexts::add))));
            return contexts.size() == 1 ? contexts.iterator().next() : null;
        }

        private boolean plannedSystem(final String name) {
            final ExternalSystem external = workspace.external(name);
            return external != null && external.planned();
        }

        /**
         * Conceptual dependencies of the applications on other systems; an owner that is no system of the workspace
         * is reported.
         */
        private List<ConceptualRelation> conceptualRelations() {
            final List<ConceptualRelation> result = new ArrayList<>();
            for (final ApplicationInput input : inputs.values()) {
                if (!input.analysed()) {
                    continue;
                }
                final boolean framed = boundedContexts(input);
                final Map<String, ConceptualRelation> merged = new TreeMap<>();
                for (final ConceptualDependency dependency : input.model().partitioning().dependencies()) {
                    if (workspace.application(dependency.owner()) == null
                        && workspace.external(dependency.owner()) == null) {
                        findings.add(SystemFinding.of(Category.FOREIGN_CONCEPT_OWNER_UNKNOWN, input.name(),
                            dependency.owner(), input.name() + " uses concepts of " + dependency.owner()
                                + ", which is no system of the workspace"));
                        continue;
                    }
                    final String partition = framed ? dependency.partition() : null;
                    merged.merge(partition + "\n" + dependency.owner(), new ConceptualRelation(input.name(),
                        partition, dependency.owner(), dependency.concepts(), dependency.usedBy()),
                        (first, second) -> new ConceptualRelation(first.from(), first.fromPartition(), first.to(),
                            union(first.concepts(), second.concepts()), union(first.usedBy(), second.usedBy())));
                }
                result.addAll(merged.values());
            }
            return result;
        }

        private static SortedSet<TypeRef> union(final Set<TypeRef> first, final Set<TypeRef> second) {
            final SortedSet<TypeRef> result = new TreeSet<>(first);
            result.addAll(second);
            return result;
        }

        // ------------------------------------------------------------------------------------------ declared

        private void declare(final DeclaredRelation relation) {
            final Declared source = new Declared(relation.location());
            final ApplicationInput from = inputs.get(relation.from());
            if (from == null) {
                resolveTargets(relation, null).forEach(target -> relations.add(
                    new InterfaceRelation(new End(relation.from(), null), target, source)));
                return;
            }
            if (!from.analysed()) {
                findings.add(SystemFinding.of(Category.TARGET_NOT_ANALYSED, relation.from(), relation.client(),
                    "relation" + relation.at() + " names client " + relation.client() + " of " + relation.from()
                        + ", which was not analysed"));
                resolveTargets(relation, null).forEach(target -> relations.add(
                    new InterfaceRelation(new End(relation.from(), null), target, source)));
                return;
            }
            final Optional<UsedInterface> client = client(relation);
            if (client.isEmpty()) {
                return;
            }
            declaredClients.add(key(client.get()));
            final List<End> targets = resolveTargets(relation, client.get());
            targets.forEach(target -> relations.add(
                new InterfaceRelation(new End(relation.from(), client.get().client()), target, source)));
            final Set<String> declaredTargets = new TreeSet<>(targets.stream().map(End::participant).toList());
            final InterfaceMatcher.Result derived = InterfaceMatcher.match(client.get(), othersOffered(relation.from()),
                this::prefix);
            if (derived.applications().size() == 1 && !declaredTargets.equals(derived.applications())) {
                findings.add(SystemFinding.of(Category.OVERRIDDEN_DERIVATION, relation.from(),
                    client.get().client().simpleName(), "the declaration" + relation.at() + " replaces the derived "
                        + "target " + derived.applications().iterator().next()));
            }
        }

        private Optional<UsedInterface> client(final DeclaredRelation relation) {
            final List<UsedInterface> named = clients.get(relation.from()).stream()
                .filter(candidate -> candidate.named(relation.client())).toList();
            final Set<TypeRef> types = new TreeSet<>(named.stream().map(UsedInterface::client).toList());
            if (types.isEmpty()) {
                findings.add(SystemFinding.of(Category.UNKNOWN_REFERENCE, relation.from(), relation.client(),
                    "relation" + relation.at() + ": " + relation.from() + " has no client " + relation.client()));
                return Optional.empty();
            }
            if (types.size() > 1) {
                findings.add(SystemFinding.of(Category.UNKNOWN_REFERENCE, relation.from(), relation.client(),
                    "relation" + relation.at() + ": the client name " + relation.client() + " is ambiguous in "
                        + relation.from() + "; use the qualified name"));
                return Optional.empty();
            }
            return Optional.of(named.getFirst());
        }

        private List<End> resolveTargets(final DeclaredRelation relation, final UsedInterface client) {
            final ApplicationInput target = inputs.get(relation.to());
            if (target == null) {
                return List.of(new End(relation.to(), null));
            }
            if (!target.analysed()) {
                if (relation.interfaceName() != null) {
                    findings.add(SystemFinding.of(Category.TARGET_NOT_ANALYSED, relation.to(),
                        relation.interfaceName(), "relation" + relation.at() + " names interface "
                            + relation.interfaceName() + " of " + relation.to() + ", which was not analysed"));
                }
                return List.of(new End(relation.to(), null));
            }
            if (relation.interfaceName() != null) {
                final Set<TypeRef> named = new TreeSet<>(offered.get(relation.to()).stream()
                    .map(OfferedInterface::type)
                    .filter(type -> type.qualifiedName().equals(relation.interfaceName())
                        || type.simpleName().equals(relation.interfaceName()))
                    .toList());
                if (named.size() != 1) {
                    findings.add(SystemFinding.of(Category.UNKNOWN_REFERENCE, relation.to(),
                        relation.interfaceName(), "relation" + relation.at() + ": " + relation.to()
                            + (named.isEmpty() ? " offers no interface " : " offers more than one interface named ")
                            + relation.interfaceName()));
                    return List.of();
                }
                return List.of(new End(relation.to(), named.iterator().next()));
            }
            if (client != null) {
                final String prefix = relation.prefix() != null ? relation.prefix() : prefix(relation.to());
                final InterfaceMatcher.Result result = InterfaceMatcher.match(client, offered.get(relation.to()),
                    application -> prefix);
                final Set<TypeRef> hit = new TreeSet<>();
                result.hits().getOrDefault(relation.to(), Map.of()).keySet()
                    .forEach(offeredInterface -> hit.add(offeredInterface.type()));
                if (!hit.isEmpty()) {
                    return hit.stream().map(type -> new End(relation.to(), type)).toList();
                }
            }
            return List.of(new End(relation.to(), null));
        }

        // ------------------------------------------------------------------------------------------- derived

        private void derive(final UsedInterface client) {
            if (declaredClients.contains(key(client))) {
                return;
            }
            final String application = client.application();
            final String name = client.client().simpleName();
            if (!client.hasEndpoints()) {
                if (client.ownPartner()) {
                    partner(client);
                    return;
                }
                findings.add(SystemFinding.of(Category.NO_HTTP_ENDPOINTS, application, name,
                    name + " declares no HTTP methods and paths; declare its target in the workspace file"));
                return;
            }
            final InterfaceMatcher.Result result = InterfaceMatcher.match(client, allOffered(), this::prefix);
            final Set<String> others = new TreeSet<>(result.applications());
            others.remove(application);
            // of several applications, the only one offering every operation of the client is its target
            final List<String> complete = others.stream().filter(other -> result.unmatchedFor(other).isEmpty())
                .toList();
            if (others.size() == 1) {
                connect(client, result, others.iterator().next());
            } else if (others.size() > 1 && complete.size() == 1) {
                final String target = complete.getFirst();
                connect(client, result, target);
                final int all = result.withEndpoint().size();
                final List<String> partly = others.stream().filter(other -> !other.equals(target))
                    .map(other -> other + " with " + (all - result.unmatchedFor(other).size()) + " of " + all)
                    .toList();
                findings.add(SystemFinding.of(Category.CLIENT_TARGET_BY_COVERAGE, application, name,
                    name + " is connected with " + target + ", which offers all its " + all
                        + " operations; it also matches " + String.join(", ", partly) + " operations"));
            } else if (others.size() > 1) {
                findings.add(SystemFinding.of(Category.AMBIGUOUS_CLIENT, application, name,
                    name + " matches interfaces of " + String.join(", ", others)
                        + "; declare its target in the workspace file"));
            } else if (result.applications().contains(application)) {
                findings.add(SystemFinding.of(Category.SELF_CALL, application, name,
                    name + " only matches interfaces of its own application"));
            } else if (client.ownPartner()) {
                partner(client);
            } else {
                final List<String> notAnalysed = inputs.values().stream().filter(input -> !input.analysed())
                    .map(ApplicationInput::name).toList();
                findings.add(SystemFinding.of(Category.UNMATCHED_CLIENT, application, name,
                    name + (client.configKey() == null ? "" : " (partner system " + client.configKey()
                        + " in the configuration)") + " matches no interface in the workspace; declare its target"
                        + " in the workspace file"
                        + (notAnalysed.isEmpty() ? "" : " (not analysed: " + String.join(", ", notAnalysed) + ")")));
            }
        }

        /** Connects a client with the interfaces of the target application it hits; its other operations are findings. */
        private void connect(final UsedInterface client, final InterfaceMatcher.Result result, final String target) {
            final String application = client.application();
            final String name = client.client().simpleName();
            result.hits().get(target).forEach((offeredInterface, matches) -> relations.add(new InterfaceRelation(
                new End(application, client.client()), new End(target, offeredInterface.type()),
                new Derived(matches))));
            result.unmatchedFor(target).forEach(operation -> findings.add(SystemFinding.of(
                Category.UNMATCHED_OPERATION, application, name + "." + operation,
                "operation " + operation + " of " + name + " matches no operation of " + target)));
        }

        /**
         * Connects a client that matches no offered interface with the partner system it names: an application or
         * external system of that name, or else a partner system of its own, named after the address from the code
         * or, if that is unknown, after the client.
         */
        private void partner(final UsedInterface client) {
            final String target = client.partnerName();
            if (workspace.application(target) == null && workspace.external(target) == null) {
                partners.computeIfAbsent(target, key -> new ExternalSystem(key, ExternalSystem.Kind.PARTNER,
                    client.target() == null ? "target unknown" : "address from the code"));
            }
            if (client.target() == null) {
                findings.add(SystemFinding.of(Category.TARGET_UNKNOWN, client.application(),
                    client.client().qualifiedName(), "the target of " + client.client().simpleName()
                        + " is not in the code; it is shown as partner system " + target));
            }
            relations.add(new InterfaceRelation(new End(client.application(), client.client()), new End(target, null),
                new Derived(List.of())));
        }

        private List<OfferedInterface> allOffered() {
            return offered.values().stream().flatMap(List::stream).toList();
        }

        private List<OfferedInterface> othersOffered(final String application) {
            return offered.entrySet().stream().filter(entry -> !entry.getKey().equals(application))
                .flatMap(entry -> entry.getValue().stream()).toList();
        }

        private String prefix(final String application) {
            final Application found = workspace.application(application);
            return found == null ? null : found.pathPrefix();
        }

        private static String key(final UsedInterface client) {
            return client.application() + " " + client.client().qualifiedName() + " " + client.adapter();
        }

        // ------------------------------------------------------------------------------------------- context

        private List<ContextRelation> contextRelations() {
            final Map<String, List<InterfaceRelation>> pairs = new TreeMap<>();
            for (final InterfaceRelation relation : relations) {
                if (!relation.from().participant().equals(relation.to().participant())) {
                    pairs.computeIfAbsent(relation.from().participant() + "\n" + relation.to().participant(),
                        key -> new ArrayList<>()).add(relation);
                }
            }
            final List<ContextRelation> result = new ArrayList<>();
            pairs.forEach((pair, members) -> result.add(contextRelation(members.getFirst().from().participant(),
                members.getFirst().to().participant(), members)));
            return result;
        }

        private ContextRelation contextRelation(final String downstream, final String upstream,
                final List<InterfaceRelation> members) {
            final Optional<RelationKind> declared = workspace.relations().stream()
                .filter(relation -> relation.from().equals(downstream) && relation.to().equals(upstream))
                .map(DeclaredRelation::kind).filter(Objects::nonNull).findFirst();
            final List<KindSuggestion> suggestions = suggestions(downstream, members);
            final Set<RelationKind> kinds = new TreeSet<>(suggestions.stream().map(KindSuggestion::kind).toList());
            if (declared.isPresent()) {
                return new ContextRelation(downstream, upstream, declared.get(), Origin.DECLARED, List.of(),
                    distinct(suggestions.stream().filter(suggestion -> suggestion.kind() != declared.get())
                        .toList()));
            }
            final String subject = downstream + " -> " + upstream;
            if (kinds.size() == 1) {
                final List<String> evidence = suggestions.stream().flatMap(suggestion -> suggestion.evidence()
                    .stream()).distinct().sorted().toList();
                return new ContextRelation(downstream, upstream, kinds.iterator().next(), Origin.SUGGESTED, evidence,
                    List.of());
            }
            if (kinds.size() > 1) {
                findings.add(SystemFinding.of(Category.CONFLICTING_SUGGESTIONS, downstream, subject,
                    "the clients suggest different kinds: " + String.join(", ", kinds.stream()
                        .map(RelationKind::label).toList()) + "; declare the kind in the workspace file"));
            } else {
                findings.add(SystemFinding.of(Category.RELATION_WITHOUT_KIND, downstream, subject,
                    "neither declared nor suggested"));
            }
            return new ContextRelation(downstream, upstream, null, Origin.NONE, List.of(), distinct(suggestions));
        }

        private List<KindSuggestion> suggestions(final String downstream, final List<InterfaceRelation> members) {
            final ApplicationInput input = inputs.get(downstream);
            if (input == null || !input.analysed()) {
                return List.of();
            }
            final Map<String, UsedInterface> byClient = new TreeMap<>();
            for (final InterfaceRelation relation : members) {
                if (relation.from().type() != null) {
                    clients.get(downstream).stream().filter(client -> client.client().equals(relation.from().type()))
                        .forEach(client -> byClient.putIfAbsent(key(client), client));
                }
            }
            final List<KindSuggestion> result = new ArrayList<>();
            for (final UsedInterface client : byClient.values()) {
                for (final RelationKindRule rule : rules) {
                    rule.suggest(client, input.model()).ifPresent(result::add);
                }
            }
            return result;
        }

        private static List<KindSuggestion> distinct(final List<KindSuggestion> suggestions) {
            final Map<String, KindSuggestion> byKind = new TreeMap<>();
            suggestions.forEach(suggestion -> byKind.merge(suggestion.kind() + "\n" + suggestion.rule(), suggestion,
                (first, second) -> new KindSuggestion(first.kind(), first.rule(),
                    Stream.concat(first.evidence().stream(), second.evidence().stream()).distinct()
                        .sorted().toList())));
            return List.copyOf(byKind.values());
        }
    }
}
