package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Computes the view of every use case: from its entry, which is the same as for the sequence diagrams plus the
 * receivers of messages, everything reachable through calls inside the application and, at its rims, through the code
 * of the adapters. Nothing is invented: where the chain cannot be followed, the view names an open end.
 *
 * <p>Value objects, identities, enums, commands, queries, read models, application models and events are not
 * participants, as in the sequence diagrams. A call through an interface with several implementations reaches every
 * implementation in scope. Every type appears once.
 */
public final class UseCaseViewService {

    private static final Set<Role> HIDDEN = EnumSet.of(Role.VALUE_OBJECT, Role.IDENTITY, Role.DOMAIN_COMMAND,
        Role.READ_MODEL, Role.APPLICATION_MODEL, Role.DOMAIN_EVENT);

    private static final Set<Role> OUTBOUND_PORTS = EnumSet.of(Role.SECONDARY_PORT, Role.REPOSITORY, Role.PORT);

    /** Roles of the code that may call a use case inside the application. */
    private static final Set<Role> SERVICES = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE);

    /** Exceptions of the JDK an exception of an application extends. */
    private static final Set<String> EXCEPTIONS = Set.of("java.lang.Throwable", "java.lang.Exception",
        "java.lang.RuntimeException", "java.lang.Error", "java.lang.IllegalArgumentException",
        "java.lang.IllegalStateException", "java.io.UncheckedIOException", "java.io.IOException");

    /** Methods of repositories and ports that store or change data. */
    private static final Pattern WRITING = Pattern.compile(
        "(save|persist|insert|update|upsert|delete|remove|merge|store|write|flush|executeUpdate|executeBatch|add|put"
            + "|create|sync|import|replace|purge|truncate|bulk).*");

    /**
     * Calls that say nothing about reading or writing on their own: building a query, which a later call executes,
     * and reaching the connection beneath, e.g. for a JDBC batch.
     */
    private static final Pattern NEUTRAL = Pattern.compile(
        "create(Native|Named|StoredProcedure)?Query.*|createCriteria.*|createEntityGraph.*|getCriteriaBuilder"
            + "|unwrap|getDelegate|getConnection|getSession|getReference");

    private static final Comparator<Participant> ORDER = Comparator.comparing(Participant::layer)
        .thenComparing(participant -> participant.type().simpleName())
        .thenComparing(participant -> participant.type().qualifiedName());

    /**
     * Tells whether the name of a method stores or changes data.
     *
     * @param method name of the method
     * @return {@code true} for a writing method
     */
    public static boolean writing(final String method) {
        return !NEUTRAL.matcher(method).matches() && WRITING.matcher(method).matches();
    }

    /**
     * Tells how a call of an adapter accesses the data: by its own name, or for a call that says nothing on its own
     * (building a query, reaching the connection) by the name of the method of the port it serves.
     *
     * @param call   name of the called method, e.g. {@code createQuery} or {@code persist}
     * @param method name of the method of the port, e.g. {@code findAll} or {@code syncAll}
     * @return writing or reading
     */
    public static AccessKind access(final String call, final String method) {
        if (NEUTRAL.matcher(call).matches()) {
            return writing(method) ? AccessKind.WRITE : AccessKind.READ;
        }
        return writing(call) ? AccessKind.WRITE : AccessKind.READ;
    }

    /**
     * The views of the selected use cases and the kinds of all use cases, decided from what they reach.
     *
     * @param views the views, in the order of their entries: use cases, then receivers of messages
     * @param kinds whether each use case reads, and the contradictions to its marks
     */
    public record Result(List<UseCaseView> views, UseCaseKinds kinds) {

        /**
         * Copies the list.
         *
         * @param views views; required
         * @param kinds kinds; required
         */
        public Result {
            views = List.copyOf(views);
            Objects.requireNonNull(kinds, "kinds");
        }
    }

    /**
     * Computes the views.
     *
     * @param model         the architecture model
     * @param rims          facts of the adapters per method
     * @param extraEntries  further entry points named in the configuration
     * @param settings      selection of the use cases
     * @return the views, in the order of their entries: use cases, then receivers of messages
     */
    public List<UseCaseView> views(final ArchitectureModel model, final RimFacts rims,
            final List<TypeRef> extraEntries, final UseCaseViewSettings settings) {
        return viewsAndKinds(model, rims, extraEntries, settings).views();
    }

    /**
     * Computes the views and decides for every use case whether it reads, from what its chain reaches.
     *
     * @param model         the architecture model
     * @param rims          facts of the adapters per method
     * @param extraEntries  further entry points named in the configuration
     * @param settings      selection of the use cases
     * @return the views of the selected entries and the kinds of all use cases; nothing if the views are switched off
     */
    public Result viewsAndKinds(final ArchitectureModel model, final RimFacts rims,
            final List<TypeRef> extraEntries, final UseCaseViewSettings settings) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(rims, "rims");
        Objects.requireNonNull(settings, "settings");
        if (!settings.enabled()) {
            return new Result(List.of(), UseCaseKinds.none());
        }
        final SequenceEntries entries = new SequenceEntries(model);
        final Set<TypeRef> useCases = new TreeSet<>(entries.useCases(true));
        final Set<TypeRef> starts = new TreeSet<>(useCases);
        if (extraEntries != null) {
            extraEntries.stream().filter(model.types()::containsKey).forEach(starts::add);
        }
        final List<UseCaseView> views = new ArrayList<>();
        final Map<TypeRef, Boolean> reading = new TreeMap<>();
        final List<TypeRef> conflicts = new ArrayList<>();
        for (final TypeRef start : starts) {
            final TypeInfo info = model.types().get(start);
            final EntryKind kind = info != null && info.kind() == TypeKind.INTERFACE ? EntryKind.USE_CASE
                : EntryKind.SERVICE;
            final Builder builder = new Builder(model, rims, entries);
            final UseCaseView view = builder.useCase(start, kind, entries.marked(start));
            final boolean reads = view.kind() == AccessKind.READ;
            if (useCases.contains(start)) {
                reading.put(start, reads);
            }
            if (builder.conflict) {
                conflicts.add(start);
            }
            if (settings.selects(start, !reads)) {
                views.add(view);
            }
        }
        for (final RimFacts.Receiver receiver : rims.receivers()) {
            if (settings.selects(receiver.adapter(), true)) {
                views.add(new Builder(model, rims, entries).receiver(receiver));
            }
        }
        return new Result(views, new UseCaseKinds(reading, conflicts));
    }

    /**
     * Returns what the outbound adapters do for the port methods a use case reaches, in the order they are reached:
     * the same traversal as for its view.
     *
     * @param model the architecture model
     * @param rims  facts of the adapters per method
     * @param entry the entry of the use case: a use case, a service or a receiver of messages
     * @return the steps, each once; empty for an unknown entry
     */
    public List<RimFacts.PortStep> reachedSteps(final ArchitectureModel model, final RimFacts rims,
            final TypeRef entry) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(rims, "rims");
        Objects.requireNonNull(entry, "entry");
        final SequenceEntries entries = new SequenceEntries(model);
        final Builder builder = new Builder(model, rims, entries);
        final Optional<RimFacts.Receiver> receiver = rims.receivers().stream()
            .filter(candidate -> candidate.adapter().equals(entry)).findFirst();
        if (receiver.isPresent()) {
            builder.receiver(receiver.get());
        } else if (model.types().containsKey(entry)) {
            final TypeInfo info = model.types().get(entry);
            builder.useCase(entry, info.kind() == TypeKind.INTERFACE ? EntryKind.USE_CASE : EntryKind.SERVICE,
                entries.marked(entry));
        }
        return List.copyOf(builder.reached);
    }

    /**
     * Collects the view of one entry.
     */
    private static final class Builder {

        private final ArchitectureModel model;
        private final RimFacts rims;
        private final SequenceEntries entries;
        private final Map<TypeRef, Participant> participants = new LinkedHashMap<>();
        private final Set<CallEdge> edges = new TreeSet<>();
        private final Set<CallStep> callSteps = new TreeSet<>();
        private final Map<String, Endpoint> endpoints = new TreeMap<>();
        private final Map<TypeRef, AccessKind> aggregates = new TreeMap<>();
        private final Set<OpenEndKey> openEnds = new TreeSet<>();
        private final Set<String> visited = new HashSet<>();
        private final Deque<Visit> queue = new ArrayDeque<>();
        private final Set<RimFacts.PortStep> reached = new LinkedHashSet<>();
        private final Set<AccessKind> accesses = EnumSet.noneOf(AccessKind.class);
        private boolean conflict;

        Builder(final ArchitectureModel model, final RimFacts rims, final SequenceEntries entries) {
            this.model = model;
            this.rims = rims;
            this.entries = entries;
        }

        /**
         * Follows the chain of a use case; it reads when it is marked as reading or reaches only reading accesses.
         */
        UseCaseView useCase(final TypeRef entry, final EntryKind kind, final boolean marked) {
            final List<RimFacts.Caller> callers = rims.callers().stream()
                .filter(caller -> caller.useCase().equals(entry)).toList();
            final List<String> operations = new ArrayList<>();
            for (final RimFacts.Caller caller : callers) {
                add(caller.adapter(), ViewLayer.INBOUND_ADAPTER, Reach.CALLER);
                edges.add(new CallEdge(caller.adapter().qualifiedName(), entry.qualifiedName(), false));
                operations.addAll(caller.operations());
            }
            if (callers.isEmpty() && !calledInside(entry)) {
                openEnds.add(new OpenEndKey(entry, OpenEndReason.NO_INBOUND_ADAPTER));
            }
            final TypeInfo info = model.types().get(entry);
            if (kind == EntryKind.USE_CASE) {
                add(entry, ViewLayer.INBOUND_PORT, Reach.DIRECT);
                final List<TypeRef> implementations = implementations(entry);
                if (implementations.isEmpty()) {
                    openEnds.add(new OpenEndKey(entry, OpenEndReason.NO_IMPLEMENTATION));
                }
                for (final TypeRef implementation : implementations) {
                    add(implementation, ViewLayer.APPLICATION, Reach.DIRECT);
                    edges.add(new CallEdge(entry.qualifiedName(), implementation.qualifiedName(), false));
                    publicMethods(info).forEach(method -> enqueue(implementation, method));
                }
            } else {
                add(entry, ViewLayer.APPLICATION, Reach.DIRECT);
                publicMethods(info).forEach(method -> enqueue(entry, method));
            }
            run();
            conflict = UseCaseKinds.conflict(marked, accesses);
            return build(new EntryPoint(kind, entry, null, operations), input(info),
                UseCaseKinds.reads(marked, accesses) ? AccessKind.READ : AccessKind.WRITE);
        }

        UseCaseView receiver(final RimFacts.Receiver receiver) {
            add(receiver.adapter(), ViewLayer.INBOUND_ADAPTER, Reach.DIRECT);
            for (final CallSite call : receiver.calls()) {
                // the calls of a receiver come from the facts of its adapter, without the method that makes them
                call(receiver.adapter(), null, call);
            }
            run();
            return build(new EntryPoint(EntryKind.MESSAGE_RECEIVER, receiver.adapter(), receiver.channel(), null),
                null, AccessKind.UNKNOWN);
        }

        private void run() {
            while (!queue.isEmpty()) {
                final Visit visit = queue.poll();
                final TypeInfo info = model.types().get(visit.type());
                if (info == null) {
                    continue;
                }
                for (final MethodInfo method : info.methods()) {
                    if (method.name().equals(visit.method())) {
                        method.calls().forEach(call -> call(visit.type(), method, call));
                    }
                }
            }
        }

        /**
         * Notes the call that makes an edge from the calling type, with its method and line; without the calling
         * method, e.g. of a receiver of messages, both stay unknown.
         */
        private void step(final TypeRef from, final MethodInfo caller, final CallSite call) {
            callSteps.add(new CallStep(from.qualifiedName(), caller == null ? "" : caller.name(),
                call.owner().qualifiedName(), call.method(), caller == null ? 0 : caller.lineOf(call).orElse(0)));
        }

        /**
         * Follows one call from a participant.
         */
        private void call(final TypeRef from, final MethodInfo caller, final CallSite call) {
            final TypeRef owner = call.owner();
            if (owner.equals(from)) {
                enqueue(from, call.method());
                return;
            }
            final List<RimFacts.PortStep> steps = rims.steps(owner, call.method());
            final TypeInfo info = model.types().get(owner);
            if (info == null && steps.isEmpty()) {
                return;
            }
            final ResolvedRoles roles = model.rolesOf(owner);
            if (hidden(owner, info, roles)) {
                return;
            }
            if (OUTBOUND_PORTS.stream().anyMatch(roles::has) || !steps.isEmpty()) {
                step(from, caller, call);
                port(from, owner, call.method(), steps, roles);
                return;
            }
            if (info.kind() == TypeKind.INTERFACE) {
                final List<TypeRef> implementations = implementations(owner);
                if (implementations.isEmpty() && roles.isEmpty()) {
                    // an interface without role nobody implements in the code is a callback, e.g. an observer of the
                    // progress the caller passes as lambda: no open end of the chain
                    return;
                }
                if (implementations.isEmpty()) {
                    edge(from, owner, layer(roles), Reach.DIRECT, false);
                    step(from, caller, call);
                    openEnds.add(new OpenEndKey(owner, OpenEndReason.NO_IMPLEMENTATION));
                    return;
                }
                edge(from, owner, layer(roles), Reach.DIRECT, false);
                step(from, caller, call);
                final boolean several = implementations.size() > 1;
                for (final TypeRef implementation : implementations) {
                    edge(owner, implementation, layer(model.rolesOf(implementation)),
                        several ? Reach.VIA_INTERFACE : Reach.DIRECT, several);
                    enqueue(implementation, call.method());
                }
                return;
            }
            if (roles.isEmpty()) {
                // a helper without role, e.g. the state of one derivation: the chain runs through it, its calls count
                // for the use case, the helper itself is not drawn
                enqueue(owner, call.method());
                return;
            }
            edge(from, owner, layer(roles), Reach.DIRECT, false);
            step(from, caller, call);
            if (roles.has(Role.AGGREGATE_ROOT)) {
                aggregates.putIfAbsent(owner, AccessKind.READ);
            }
            enqueue(owner, call.method());
        }

        /**
         * A call of an outbound port: its adapters with what they do for the method, adapters in scope, or an open
         * end.
         */
        private void port(final TypeRef from, final TypeRef port, final String method,
                final List<RimFacts.PortStep> steps, final ResolvedRoles roles) {
            edge(from, port, ViewLayer.OUTBOUND_PORT, Reach.DIRECT, false);
            roles.dddRole().filter(role -> role.role() == Role.REPOSITORY)
                .map(role -> role.details().aggregate()).filter(Objects::nonNull)
                .ifPresent(aggregate -> aggregates.merge(aggregate,
                    writing(method) ? AccessKind.WRITE : AccessKind.READ, Builder::stronger));
            boolean shown = false;
            for (final RimFacts.PortStep step : steps) {
                shown |= UseCaseKinds.collect(step, accesses);
            }
            final AccessKind named = UseCaseKinds.ofPortMethod(method);
            if (!shown && named != AccessKind.UNKNOWN) {
                // without anything the adapter shows, the name of the port method tells
                accesses.add(named);
            }
            if (!steps.isEmpty()) {
                reached.addAll(steps);
                for (final RimFacts.PortStep step : steps) {
                    edge(port, step.adapter(), ViewLayer.OUTBOUND_ADAPTER, Reach.DIRECT, false);
                    for (final TypeRef repository : step.persistence()) {
                        edge(step.adapter(), repository, ViewLayer.PERSISTENCE, Reach.DIRECT, false);
                    }
                    final String source = step.persistence().size() == 1
                        ? step.persistence().getFirst().qualifiedName() : step.adapter().qualifiedName();
                    for (final Endpoint reached : step.endpoints()) {
                        // the name of the port method tells what the use case does with the entries of a table
                        final Endpoint endpoint = reached.kind() == EndpointKind.TABLE
                            ? reached.withUses(TableUse.of(step.method())) : reached;
                        endpoints.merge(endpoint.id(), endpoint, (known, other) -> new Endpoint(known.kind(),
                            known.name(), known.detail(), stronger(known.access(), other.access()),
                            known.configured() || other.configured(), known.contractChannel())
                            .withUses(other.uses()).withUses(known.uses()));
                        edges.add(new CallEdge(source, endpoint.id(), false));
                    }
                }
                return;
            }
            final List<TypeRef> implementations = implementations(port);
            if (implementations.isEmpty() && !rims.hasAdapter(port)) {
                openEnds.add(new OpenEndKey(port, OpenEndReason.PORT_WITHOUT_ADAPTER));
                return;
            }
            for (final TypeRef implementation : implementations) {
                edge(port, implementation, ViewLayer.OUTBOUND_ADAPTER, Reach.DIRECT, false);
                enqueue(implementation, method);
            }
        }

        private void edge(final TypeRef from, final TypeRef to, final ViewLayer layer, final Reach reach,
                final boolean viaInterface) {
            add(to, layer, reach);
            edges.add(new CallEdge(from.qualifiedName(), to.qualifiedName(), viaInterface));
        }

        private void add(final TypeRef type, final ViewLayer layer, final Reach reach) {
            final TypePlacement placement = model.placements().get(type);
            final PartRef part = placement == null ? null : placement.part();
            participants.putIfAbsent(type, new Participant(type, layer, part, reach));
        }

        private void enqueue(final TypeRef type, final String method) {
            if (visited.add(type.qualifiedName() + "#" + method)) {
                queue.add(new Visit(type, method));
            }
        }

        private boolean hidden(final TypeRef type, final TypeInfo info, final ResolvedRoles roles) {
            return HIDDEN.stream().anyMatch(roles::has) || info != null && (info.kind() == TypeKind.ENUM
                || info.kind() == TypeKind.RECORD && roles.isEmpty() || exception(info)) || entries.isQuery(type);
        }

        /**
         * Exceptions are thrown, not participants: a type extending an exception of the JDK or another exception of
         * the model, or a type outside the model named as an exception, e.g. of a library.
         */
        private boolean exception(final TypeInfo info) {
            final Set<String> seen = new HashSet<>();
            TypeInfo current = info;
            while (current != null && seen.add(current.type().qualifiedName())) {
                for (final TypeRef supertype : current.supertypes()) {
                    if (EXCEPTIONS.contains(supertype.qualifiedName()) || !model.types().containsKey(supertype)
                        && supertype.simpleName().endsWith("Exception")) {
                        return true;
                    }
                }
                current = current.supertypes().stream().map(model.types()::get).filter(Objects::nonNull)
                    .filter(candidate -> candidate.kind() != TypeKind.INTERFACE).findFirst().orElse(null);
            }
            return false;
        }

        /**
         * Tells whether a service of the application calls the entry, e.g. a handler that hands a decision on to
         * another use case: such an entry is called inside, not left without caller. A caller without role, e.g. a
         * controller the configuration does not know as adapter, does not count: that is the open end to show.
         */
        private boolean calledInside(final TypeRef entry) {
            final Set<TypeRef> own = new HashSet<>(implementations(entry));
            own.add(entry);
            return model.types().values().stream().filter(type -> !own.contains(type.type()))
                .filter(type -> SERVICES.stream().anyMatch(model.rolesOf(type.type())::has))
                .flatMap(type -> type.methods().stream()).flatMap(method -> method.calls().stream())
                .anyMatch(call -> call.owner().equals(entry));
        }

        /** The classes implementing a type, also through interfaces in between, e.g. an extension of a port. */
        private List<TypeRef> implementations(final TypeRef type) {
            final Set<TypeRef> through = new HashSet<>(Set.of(type));
            boolean grown = true;
            while (grown) {
                grown = model.types().values().stream().filter(candidate -> candidate.kind() == TypeKind.INTERFACE)
                    .filter(candidate -> candidate.supertypes().stream().anyMatch(through::contains))
                    .map(candidate -> through.add(candidate.type())).reduce(false, Boolean::logicalOr);
            }
            return model.types().values().stream()
                .filter(candidate -> candidate.supertypes().stream().anyMatch(through::contains))
                .filter(candidate -> candidate.kind() == TypeKind.CLASS || candidate.kind() == TypeKind.RECORD)
                .map(TypeInfo::type)
                .sorted()
                .toList();
        }

        private static List<String> publicMethods(final TypeInfo info) {
            return info == null ? List.of() : info.methods().stream().filter(MethodInfo::publicMethod)
                .map(MethodInfo::name).distinct().sorted().toList();
        }

        private TypeRef input(final TypeInfo info) {
            if (info == null) {
                return null;
            }
            return info.methods().stream().filter(MethodInfo::publicMethod)
                .flatMap(method -> method.parameterTypes().stream())
                .filter(type -> model.rolesOf(type).has(Role.DOMAIN_COMMAND))
                .sorted().findFirst().orElse(null);
        }

        private static ViewLayer layer(final ResolvedRoles roles) {
            if (roles.has(Role.PRIMARY_ADAPTER)) {
                return ViewLayer.INBOUND_ADAPTER;
            }
            if (roles.has(Role.SECONDARY_ADAPTER)) {
                return ViewLayer.OUTBOUND_ADAPTER;
            }
            if (roles.has(Role.PRIMARY_PORT)) {
                return ViewLayer.INBOUND_PORT;
            }
            if (OUTBOUND_PORTS.stream().anyMatch(roles::has)) {
                return ViewLayer.OUTBOUND_PORT;
            }
            if (roles.has(Role.AGGREGATE_ROOT) || roles.has(Role.ENTITY) || roles.has(Role.DOMAIN_SERVICE)) {
                return ViewLayer.DOMAIN;
            }
            return ViewLayer.APPLICATION;
        }

        private static AccessKind stronger(final AccessKind first, final AccessKind second) {
            if (first == AccessKind.WRITE || second == AccessKind.WRITE) {
                return AccessKind.WRITE;
            }
            return first == AccessKind.READ || second == AccessKind.READ ? AccessKind.READ : AccessKind.UNKNOWN;
        }

        private UseCaseView build(final EntryPoint entry, final TypeRef input, final AccessKind kind) {
            final List<Participant> sorted = participants.values().stream().sorted(ORDER).toList();
            final List<AggregateAccess> touched = aggregates.entrySet().stream()
                .map(aggregate -> new AggregateAccess(aggregate.getKey(), aggregate.getValue())).toList();
            final List<OpenEnd> open = openEnds.stream().map(key -> new OpenEnd(key.at(), key.reason())).toList();
            return new UseCaseView(entry, input, kind, sorted, List.copyOf(edges), touched,
                List.copyOf(endpoints.values().stream().sorted().toList()), open, null, List.copyOf(callSteps));
        }
    }

    /**
     * A method of a type still to follow.
     */
    private record Visit(TypeRef type, String method) {
    }

    /**
     * An open end in a sorted set.
     */
    private record OpenEndKey(TypeRef at, OpenEndReason reason) implements Comparable<OpenEndKey> {

        @Override
        public int compareTo(final OpenEndKey other) {
            final int byType = at.compareTo(other.at);
            return byType != 0 ? byType : reason.compareTo(other.reason);
        }
    }
}
