package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractProvider;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.ProcessLinks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Connections across the applications of a workspace, made once per read workspace: which use cases reach a table,
 * an external system or a channel, which use cases of other applications start a use case, which use cases a type
 * takes part in, which interfaces an application offers and uses and who is on the other side, and all elements for
 * the search.
 */
public final class WorkspaceIndex {

    private final Map<String, Map<String, ExportedViews.UseCase>> useCases = new LinkedHashMap<>();
    private final Map<String, List<View.Occurrence>> occurrences = new LinkedHashMap<>();
    private final Map<String, List<ElementRef>> startedBy = new LinkedHashMap<>();
    private final Map<String, List<View.ReachRow>> reach = new LinkedHashMap<>();
    private final Map<String, ElementRef> targets = new LinkedHashMap<>();
    private final Map<String, List<View.InterfaceRow>> interfaces = new LinkedHashMap<>();
    private final Map<String, List<ElementRef>> interfaceCallers = new LinkedHashMap<>();
    private final List<ElementRef> searchable = new ArrayList<>();
    /** Prefix of the key of a part among the notes of the search, apart from the types. */
    private static final String PART_KEY = "part:";

    /** Prefix of the key of an element of a process among the notes of the search. */
    private static final String STEP_KEY = "step:";
    /** Prefix of the key of a process among the notes of the search. */
    private static final String PROCESS_KEY = "process:";

    /** Prefix of the key of a resource of the operations among the notes of the search. */
    private static final String RESOURCE_KEY = "resource:";

    /** Prefix of the key of the method of an endpoint, which the search shows as its note. */
    private static final String ENDPOINT_KEY = "endpoint:";

    /** Prefix of the key of a relation, whose called interface the search shows as its note. */
    private static final String RELATION_KEY = "relation:";

    private final Map<String, String> roles = new LinkedHashMap<>();
    /** Titles of the contract channels by key, noted next to their messages and operations. */
    private final Map<String, String> contractTitles = new LinkedHashMap<>();

    private WorkspaceIndex() {
    }

    /**
     * Builds the index of a workspace.
     *
     * @param snapshot the read workspace
     * @return the index
     */
    public static WorkspaceIndex of(final WorkspaceSnapshot snapshot) {
        final WorkspaceIndex index = new WorkspaceIndex();
        for (final LoadedApplication loaded : snapshot.withModel()) {
            index.addApplication(loaded.name(), loaded.model());
        }
        for (final LoadedApplication loaded : snapshot.withModel()) {
            index.addContinuations(loaded.name());
        }
        for (final LoadedApplication loaded : snapshot.withModel()) {
            index.addReach(loaded.name());
        }
        for (final LoadedApplication loaded : snapshot.withModel()) {
            index.addInterfaces(loaded.name(), loaded.model(), snapshot.system());
        }
        snapshot.applications().keySet().forEach(name -> index.searchable.add(ElementRef.application(name)));
        index.searchable.addAll(index.targets.values());
        if (snapshot.system() != null) {
            final SpecificationKeys keys = SpecificationKeys.of(snapshot.system().apiContracts());
            snapshot.system().frontends().stream().filter(AnalysedFrontend::read)
                .forEach(frontend -> index.addFrontend(frontend, keys));
            index.searchable.addAll(DeploymentSearch.refs(snapshot.system().deployment(),
                snapshot.system().processLinks(), (ref, note) -> index.roles.put(key(ref.application(),
                    RESOURCE_KEY + ref.id()), note)));
            snapshot.system().contractDetails().forEach(index::addContractChannel);
            snapshot.system().apiContracts().forEach(contract -> index.addApiContract(contract, keys));
            index.addStepCalls(snapshot.system().processLinks());
            if (snapshot.system().deployment() != null) {
                snapshot.withModel().forEach(loaded -> index.addDeliveries(loaded.name(), loaded.model().views()
                    .processes(), ProcessLinks.deliveries(snapshot.system().deployment().model(), loaded.name())));
            }
            // channels found in the code and external systems of the workspace file are found even when no use
            // case reaches them
            snapshot.system().channels().forEach(channel -> index.searchable.add(
                new ElementRef(ElementRef.Kind.CHANNEL, null, channel.name(), channel.name())));
            snapshot.system().participants().stream().filter(participant -> "external".equals(participant.type()))
                .forEach(participant -> index.searchable.add(new ElementRef(ElementRef.Kind.EXTERNAL, null,
                    participant.name(), participant.name())));
            // relations by their client and the called participant, noted with the interface they call
            snapshot.system().interfaceRelations().forEach(link -> {
                final ElementRef relation = ElementRef.relation(link.from(), link.client(), link.to(),
                    link.interfaceType());
                index.searchable.add(relation);
                if (link.interfaceType() != null) {
                    index.roles.putIfAbsent(key(link.from(), RELATION_KEY + relation.id()),
                        ElementRef.simple(link.interfaceType()));
                }
            });
        }
        return index;
    }

    /**
     * Makes a contract channel searchable by its title and its name, and its messages and operations as elements of
     * their own that lead to the channel.
     */
    private void addContractChannel(final ExportedSystem.ContractChannelDetail detail) {
        final String title = detail.title() == null || detail.title().isBlank() ? detail.name() : detail.title();
        contractTitles.put(detail.key(), title);
        searchable.add(new ElementRef(ElementRef.Kind.CONTRACT_CHANNEL, null, detail.key(), title));
        if (!title.equals(detail.name())) {
            searchable.add(new ElementRef(ElementRef.Kind.CONTRACT_CHANNEL, null, detail.key(), detail.name()));
        }
        detail.messages().forEach(message -> searchable.add(new ElementRef(ElementRef.Kind.MESSAGE, null,
            detail.key(), message)));
        detail.operations().forEach(operation -> searchable.add(new ElementRef(ElementRef.Kind.CONTRACT_OPERATION,
            null, detail.key(), operation)));
    }

    /**
     * Makes a specification of HTTP operations and its operations searchable, under the application that provides
     * it, the declared one first, under the key of the specification; what a frontend already made searchable stays
     * once.
     */
    private void addApiContract(final ApiContract contract, final SpecificationKeys keys) {
        final String application = contract.providers().stream().sorted(Comparator.comparing(
            (ContractProvider provider) -> !provider.declared())).map(ContractProvider::application).findFirst()
            .orElse("");
        final String key = keys.key(contract);
        final ElementRef specification = new ElementRef(ElementRef.Kind.SPECIFICATION, application, key, key);
        // the ids already searchable once per contract, not once per operation
        final Set<String> known = searchable.stream().filter(ref -> ref.kind() == ElementRef.Kind.SPECIFICATION
            || ref.kind() == ElementRef.Kind.OPERATION).map(ref -> ref.kind() + "|" + ref.id())
            .collect(Collectors.toSet());
        if (known.add(ElementRef.Kind.SPECIFICATION + "|" + key)) {
            searchable.add(specification);
        }
        contract.specification().operations().forEach(operation -> {
            final String id = operation.specification() + "#" + operation.id();
            if (known.add(ElementRef.Kind.OPERATION + "|" + id)) {
                searchable.add(new ElementRef(ElementRef.Kind.OPERATION, application, id,
                    operation.operationId() == null ? operation.verb() + " " + operation.path()
                        : operation.operationId()));
            }
        });
    }

    /** Makes a frontend, its routes, the descriptions of interfaces it reads and their operations searchable. */
    private void addFrontend(final AnalysedFrontend frontend, final SpecificationKeys keys) {
        searchable.add(new ElementRef(ElementRef.Kind.FRONTEND, frontend.name(), frontend.name(), frontend.name()));
        frontend.frontend().allRoutes().stream().filter(route -> route.component() != null).forEach(route ->
            searchable.add(new ElementRef(ElementRef.Kind.ROUTE, frontend.name(), route.id(), "/" + route.path())));
        frontend.frontend().components().stream().filter(component -> !component.external())
            .forEach(component -> searchable.add(new ElementRef(ElementRef.Kind.FRONTEND_ELEMENT, frontend.name(),
                component.name(), component.name())));
        frontend.frontend().services().forEach(service -> searchable.add(new ElementRef(
            ElementRef.Kind.FRONTEND_ELEMENT, frontend.name(), service.name(), service.name())));
        frontend.specifications().forEach((application, specifications) -> specifications.forEach(specification -> {
            searchable.add(new ElementRef(ElementRef.Kind.SPECIFICATION, application, keys.key(specification),
                keys.key(specification)));
            specification.operations().forEach(operation -> searchable.add(new ElementRef(ElementRef.Kind.OPERATION,
                application, operation.specification() + "#" + operation.id(), operation.operationId() == null
                    ? operation.verb() + " " + operation.path() : operation.operationId())));
        }));
    }

    /**
     * Makes the processes of an application searchable: each process and version, its elements, messages, errors and
     * work types, and the code performing its steps.
     */
    private void addProcesses(final String application, final ProcessFacts facts) {
        for (final ProcessFacts.ProcessEntry entry : facts.entries()) {
            final String key = entry.key();
            searchable.add(new ElementRef(ElementRef.Kind.PROCESS, application, key, entry.process().label()));
            final List<ProcessFacts.ProcessVersion> versions = entry.versions();
            for (int number = 1; number <= versions.size(); number++) {
                searchable.add(new ElementRef(ElementRef.Kind.PROCESS_VERSION, application, key + "@" + number,
                    entry.process().label() + " – " + versions.get(number - 1).label()));
            }
            final Set<String> named = new HashSet<>();
            for (final ProcessElement element : entry.process().elements()) {
                if (element.kind() == ElementKind.ANNOTATION) {
                    continue;
                }
                final String id = key + "#" + element.id();
                searchable.add(new ElementRef(ElementRef.Kind.PROCESS_STEP, application, id, element.label()));
                roles.put(key(application, STEP_KEY + id), element.kind().label());
                final ProcessModel model = entry.leading().model();
                if (element.message() != null) {
                    final String name = model.message(element.message()).map(message -> message.name() == null
                        ? message.id() : message.name()).orElse(element.message());
                    if (named.add("message:" + name)) {
                        searchable.add(new ElementRef(ElementRef.Kind.PROCESS_MESSAGE, application, id, name));
                    }
                }
                if (element.error() != null) {
                    final String code = model.error(element.error()).map(error -> error.code() == null ? error.id()
                        : error.code()).orElse(element.error());
                    if (named.add("error:" + code)) {
                        searchable.add(new ElementRef(ElementRef.Kind.PROCESS_ERROR, application, id, code));
                    }
                }
                final List<String> types = new ArrayList<>();
                if (element.work().workType() != null && !element.work().dynamic()) {
                    types.add(element.work().workType());
                }
                element.work().companions().forEach(companion -> types.add(companion.workType()));
                types.stream().filter(type -> named.add("work:" + type)).forEach(type -> searchable.add(
                    new ElementRef(ElementRef.Kind.WORK_TYPE, application, id, type)));
            }
        }
        facts.code().performers().stream().map(performer -> performer.type().qualifiedName()).distinct()
            .forEach(type -> searchable.add(new ElementRef(ElementRef.Kind.PROCESS_PERFORMER, application, type,
                null)));
    }

    /** Notes next to the hit of a step the systems it calls, after the kind of its element. */
    private void addStepCalls(final List<ProcessLink> links) {
        for (final ProcessLink link : links) {
            final Map<String, List<String>> calls = new LinkedHashMap<>();
            link.stepCalls().forEach(call -> calls.computeIfAbsent(call.process() + "#" + call.element(),
                ignored -> new ArrayList<>()).add(call.label()));
            calls.forEach((step, labels) -> roles.compute(key(link.application(), STEP_KEY + step), (ignored, kind) ->
                (kind == null ? "" : kind + " ") + "→ " + String.join(", ", labels.stream().distinct().toList())));
        }
    }

    /** Notes next to the hit of each deployed process the environments its application is delivered to. */
    private void addDeliveries(final String application, final ProcessFacts facts,
            final List<ProcessDelivery> deliveries) {
        final String environments = String.join(", ", deliveries.stream().map(ProcessDelivery::environment)
            .distinct().toList());
        if (environments.isEmpty()) {
            return;
        }
        facts.entries().stream().filter(ProcessFacts.ProcessEntry::deployed).forEach(entry -> roles.put(key(
            application, PROCESS_KEY + entry.key()), environments));
    }

    private void addApplication(final String application, final ExportedModel model) {
        final Map<String, ExportedViews.UseCase> own = new LinkedHashMap<>();
        for (final ExportedViews.UseCase useCase : model.views().useCases()) {
            own.put(useCase.entry(), useCase);
            searchable.add(ElementRef.useCase(application, useCase.entry()));
            for (final ExportedViews.Participant participant : useCase.participants()) {
                occurrences.computeIfAbsent(key(application, participant.type()), key -> new ArrayList<>())
                    .add(new View.Occurrence(ElementRef.useCase(application, useCase.entry()), participant.layer()));
            }
        }
        useCases.put(application, own);
        addProcesses(application, model.views().processes());
        for (final ExportedType type : model.types()) {
            searchable.add(ElementRef.type(application, type.name()));
            if (!type.roles().isEmpty()) {
                roles.put(key(application, type.name()), type.roles().getFirst().role());
            }
        }
        for (final ExportedViews.Partition partition : model.views().partitions()) {
            searchable.add(new ElementRef(ElementRef.Kind.PART, application, partition.name(), partition.name()));
            // a part is noted by its classification, a common part without one as such
            final String note = partition.classification() != null ? partition.classification()
                : "COMMON".equals(partition.kind()) ? partition.kind() : null;
            if (note != null) {
                roles.put(key(application, PART_KEY + partition.name()), note);
            }
        }
    }

    private void addContinuations(final String application) {
        for (final ExportedViews.UseCase useCase : useCases.get(application).values()) {
            for (final ExportedViews.Continuation continuation : useCase.continuations()) {
                for (final String started : continuation.useCases()) {
                    startedBy.computeIfAbsent(key(continuation.application(), started), key -> new ArrayList<>())
                        .add(ElementRef.useCase(application, useCase.entry()));
                }
            }
        }
    }

    private void addReach(final String application) {
        for (final ExportedViews.UseCase useCase : useCases.get(application).values()) {
            for (final ExportedViews.Endpoint endpoint : useCase.endpoints()) {
                final ElementRef target = target(endpoint);
                targets.putIfAbsent(targetKey(target), target);
                add(target, new View.ReachRow(ElementRef.application(application),
                    ElementRef.useCase(application, useCase.entry()), endpoint.access(), null));
                for (final ElementRef caller : startedBy.getOrDefault(key(application, useCase.entry()), List.of())) {
                    add(target, new View.ReachRow(ElementRef.application(caller.application()), caller,
                        endpoint.access(), ElementRef.useCase(application, useCase.entry())));
                }
            }
        }
    }

    private void add(final ElementRef target, final View.ReachRow row) {
        final List<View.ReachRow> rows = reach.computeIfAbsent(targetKey(target), key -> new ArrayList<>());
        if (!rows.contains(row)) {
            rows.add(row);
        }
    }

    private void addInterfaces(final String application, final ExportedModel model, final ExportedSystem system) {
        final List<View.InterfaceRow> rows = new ArrayList<>();
        final ExportedEdges edges = model.edges() == null ? ExportedEdges.EMPTY : model.edges();
        final Set<String> seen = new LinkedHashSet<>();
        for (final ExportedEdges.Inbound inbound : edges.inbound()) {
            for (final ExportedEdges.Interface api : inbound.apis()) {
                if (seen.add(api.type())) {
                    final ElementRef ref = new ElementRef(ElementRef.Kind.INTERFACE, application, api.type(), null);
                    rows.add(new View.InterfaceRow(ref, true, null, api.operations().size()));
                    searchable.add(ref);
                    // the endpoints, so that the search finds a path and leads to the interface offering it
                    api.operations().stream().filter(operation -> operation.httpMethod() != null
                        && operation.httpPath() != null).forEach(operation -> {
                            final ElementRef endpoint = ElementRef.endpoint(application, api.type(),
                                operation.httpMethod(), operation.httpPath());
                            if (roles.putIfAbsent(key(application, ENDPOINT_KEY + endpoint.id()),
                                operation.httpMethod()) == null) {
                                searchable.add(endpoint);
                            }
                        });
                    if (system != null) {
                        system.interfaceRelations().stream()
                            .filter(link -> application.equals(link.to()) && api.type().equals(link.interfaceType()))
                            .forEach(link -> interfaceCallers.computeIfAbsent(key(application, api.type()),
                                key -> new ArrayList<>()).add(participant(link.from(), system)));
                    }
                }
            }
        }
        for (final ExportedEdges.Outbound outbound : edges.outbound()) {
            for (final ExportedEdges.Interface client : outbound.clients()) {
                if (seen.add(client.type())) {
                    final ElementRef ref = new ElementRef(ElementRef.Kind.INTERFACE, application, client.type(),
                        null);
                    final ElementRef other = system == null ? null : system.interfaceRelations().stream()
                        .filter(link -> application.equals(link.from()) && (client.type().equals(link.client())
                            || client.type().equals(link.interfaceType())))
                        .map(link -> participant(link.to(), system)).findFirst().orElse(null);
                    rows.add(new View.InterfaceRow(ref, false, other, client.operations().size()));
                    searchable.add(ref);
                }
            }
        }
        interfaces.put(application, List.copyOf(rows));
    }

    private static ElementRef participant(final String name, final ExportedSystem system) {
        final boolean external = system.participants().stream()
            .anyMatch(participant -> participant.name().equals(name) && "external".equals(participant.type()));
        return external ? new ElementRef(ElementRef.Kind.EXTERNAL, null, name, name) : ElementRef.application(name);
    }

    /**
     * Returns the target of an endpoint as an element.
     *
     * @param endpoint the endpoint of a use case
     * @return a table, an external system or a channel
     */
    public static ElementRef target(final ExportedViews.Endpoint endpoint) {
        final ElementRef.Kind kind = switch (endpoint.kind()) {
            case "TABLE", "DATABASE" -> ElementRef.Kind.TABLE;
            case "CHANNEL" -> ElementRef.Kind.CHANNEL;
            default -> ElementRef.Kind.EXTERNAL;
        };
        return new ElementRef(kind, null, endpoint.name(), endpoint.name());
    }

    /**
     * Returns the use cases of an application.
     *
     * @param application name
     * @return the use cases by entry, in the order of the export
     */
    public Map<String, ExportedViews.UseCase> useCases(final String application) {
        return useCases.getOrDefault(application, Map.of());
    }

    /**
     * Returns the use cases a type takes part in.
     *
     * @param application application of the type
     * @param type        qualified name
     * @return the use cases with the layer of the type
     */
    public List<View.Occurrence> occurrences(final String application, final String type) {
        return occurrences.getOrDefault(key(application, type), List.of());
    }

    /**
     * Returns the use cases of other applications that start a use case.
     *
     * @param application application of the use case
     * @param entry       entry of the use case
     * @return the starting use cases
     */
    public List<ElementRef> startedBy(final String application, final String entry) {
        return startedBy.getOrDefault(key(application, entry), List.of());
    }

    /**
     * Returns everything that reaches a target, directly or through a use case of another application.
     *
     * @param kind kind of target
     * @param name name of the target
     * @return the rows, sorted by application and use case
     */
    public List<View.ReachRow> reach(final ElementRef.Kind kind, final String name) {
        return reach.getOrDefault(kind + "|" + name, List.of()).stream()
            .sorted(Comparator.comparing((View.ReachRow row) -> row.application().id())
                .thenComparing(row -> row.useCase().label()).thenComparing(row -> row.via() == null ? 0 : 1))
            .toList();
    }

    /**
     * Returns a known target.
     *
     * @param kind kind of target
     * @param name name
     * @return the target, empty if no use case reaches it
     */
    public Optional<ElementRef> target(final ElementRef.Kind kind, final String name) {
        return Optional.ofNullable(targets.get(kind + "|" + name));
    }

    /**
     * Returns the offered and used interfaces of an application.
     *
     * @param application name
     * @return the interfaces, offered first
     */
    public List<View.InterfaceRow> interfaces(final String application) {
        return interfaces.getOrDefault(application, List.of());
    }

    /**
     * Returns the callers of an offered interface.
     *
     * @param application application offering it
     * @param type        qualified name of the interface
     * @return the calling participants
     */
    public List<ElementRef> callers(final String application, final String type) {
        return interfaceCallers.getOrDefault(key(application, type), List.of()).stream().distinct().toList();
    }

    /**
     * Returns the first role of a type.
     *
     * @param application application of the type
     * @param type        qualified name
     * @return the role; {@code null} for a type without role or an unknown type
     */
    public String role(final String application, final String type) {
        return roles.get(key(application, type));
    }

    /**
     * What a hit of the search shows next to its name: the role of a type, of the entry of a use case and of the
     * adapter or client of an interface, the classification of a part, the contract channel of a message or an
     * operation, the kind of an element of a process, the environments of a deployed process, the kind of Kubernetes of
     * a resource, the method of an endpoint; nothing for the other kinds, whose kind the UI names.
     */
    private String note(final ElementRef ref) {
        return switch (ref.kind()) {
            case TYPE, USE_CASE, INTERFACE -> role(ref.application(), ref.id());
            case PART -> roles.get(key(ref.application(), PART_KEY + ref.id()));
            case PROCESS_STEP -> roles.get(key(ref.application(), STEP_KEY + ref.id()));
            case RESOURCE -> roles.get(key(ref.application(), RESOURCE_KEY + ref.id()));
            case PROCESS -> roles.get(key(ref.application(), PROCESS_KEY + ref.id()));
            case OPERATION -> roles.get(key(ref.application(), ENDPOINT_KEY + ref.id()));
            case RELATION -> roles.get(key(ref.application(), RELATION_KEY + ref.id()));
            case MESSAGE, CONTRACT_OPERATION -> contractTitles.get(ref.id());
            default -> null;
        };
    }

    /**
     * The number of use cases a hit of the search shows: those of an application, those reaching a table, channel or
     * external system; {@code null} for the other kinds.
     */
    private Integer useCaseCount(final ElementRef ref) {
        return switch (ref.kind()) {
            case APPLICATION -> useCases.getOrDefault(ref.id(), Map.of()).size();
            case TABLE, CHANNEL, EXTERNAL -> (int) reach(ref.kind(), ref.id()).stream()
                .map(row -> row.application().id() + "|" + row.useCase().id()).distinct().count();
            default -> null;
        };
    }

    /**
     * Searches all elements by name and groups the hits by kind.
     *
     * @param query   part of the name, at least two characters
     * @param perKind maximum number of hits listed per kind
     * @return the groups in the order of {@link #SEARCH_ORDER}; types, use cases and interfaces carry their role,
     *         parts their classification, applications and targets the number of their use cases; when not all
     *         types are listed, all hits among the types are counted by application
     */
    public List<View.SearchGroup> searchGroups(final String query, final int perKind) {
        final List<ElementRef> all = search(query, Integer.MAX_VALUE);
        final List<View.SearchGroup> groups = new ArrayList<>();
        for (final ElementRef.Kind kind : SEARCH_ORDER) {
            final List<ElementRef> ofKind = all.stream().filter(ref -> ref.kind() == kind).toList();
            if (ofKind.isEmpty()) {
                continue;
            }
            final List<View.SearchHit> hits = ofKind.stream().limit(perKind)
                .map(ref -> new View.SearchHit(ref, note(ref), useCaseCount(ref)))
                .toList();
            final List<View.SearchCount> moreIn = new ArrayList<>();
            if (kind == ElementRef.Kind.TYPE && ofKind.size() > hits.size()) {
                final Map<String, Integer> counts = new LinkedHashMap<>();
                ofKind.forEach(ref -> counts.merge(ref.application(), 1, Integer::sum));
                counts.forEach((application, count) -> moreIn.add(new View.SearchCount(application, count)));
            }
            groups.add(new View.SearchGroup(kind, hits, ofKind.size() - hits.size(), moreIn));
        }
        return groups;
    }

    /**
     * Searches all elements by name.
     *
     * @param query part of the name, at least two characters
     * @param limit maximum number of hits
     * @return the hits: exact names first, then names starting with the query, then the others
     */
    public List<ElementRef> search(final String query, final int limit) {
        final String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.length() < 2) {
            return List.of();
        }
        return searchable.stream().distinct().filter(ref -> ref.label().toLowerCase(Locale.ROOT).contains(needle))
            .sorted(Comparator.comparingInt((ElementRef ref) -> rank(ref.label().toLowerCase(Locale.ROOT), needle))
                .thenComparingInt(ref -> SEARCH_ORDER.indexOf(ref.kind())).thenComparing(ElementRef::label))
            .limit(limit).toList();
    }

    /** Kinds of elements in the order hits of the same name are listed: the code before what it reaches. */
    private static final List<ElementRef.Kind> SEARCH_ORDER = List.of(ElementRef.Kind.APPLICATION,
        ElementRef.Kind.USE_CASE, ElementRef.Kind.TYPE, ElementRef.Kind.INTERFACE, ElementRef.Kind.PART,
        ElementRef.Kind.MODULE, ElementRef.Kind.RELATION, ElementRef.Kind.TABLE, ElementRef.Kind.CHANNEL,
        ElementRef.Kind.FRONTEND,
        ElementRef.Kind.ROUTE, ElementRef.Kind.FRONTEND_ELEMENT, ElementRef.Kind.SPECIFICATION,
        ElementRef.Kind.OPERATION, ElementRef.Kind.CONTRACT_CHANNEL, ElementRef.Kind.MESSAGE,
        ElementRef.Kind.CONTRACT_OPERATION, ElementRef.Kind.EXTERNAL, ElementRef.Kind.SYSTEM, ElementRef.Kind.PROCESS,
        ElementRef.Kind.PROCESS_VERSION, ElementRef.Kind.PROCESS_STEP, ElementRef.Kind.PROCESS_MESSAGE,
        ElementRef.Kind.PROCESS_ERROR, ElementRef.Kind.WORK_TYPE, ElementRef.Kind.PROCESS_PERFORMER,
        ElementRef.Kind.ENVIRONMENT, ElementRef.Kind.DELIVERY, ElementRef.Kind.PROCESS_DELIVERY, ElementRef.Kind.CHART, ElementRef.Kind.VALUES_FILE,
        ElementRef.Kind.RESOURCE, ElementRef.Kind.CATALOG_ENTRY, ElementRef.Kind.PRODUCT_SYSTEM,
        ElementRef.Kind.BUSINESS_AREA, ElementRef.Kind.CATALOG_API, ElementRef.Kind.PROPERTY);

    /**
     * Returns the kinds of elements in the order the search lists their hits.
     *
     * @return every kind of element, each once
     */
    static List<ElementRef.Kind> searchOrder() {
        return SEARCH_ORDER;
    }

    private static int rank(final String label, final String needle) {
        if (label.equals(needle)) {
            return 0;
        }
        return label.startsWith(needle) ? 1 : 2;
    }

    private static String key(final String application, final String name) {
        return application + "|" + name;
    }

    private static String targetKey(final ElementRef target) {
        return target.kind() + "|" + target.id();
    }
}
