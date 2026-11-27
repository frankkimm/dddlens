package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Determines which types a domain diagram shows (flow rule).
 *
 * <p>
 * An overview shows every service, repository, command, event and read model of the domain and every aggregate with
 * its frame; entities and value objects outside any frame are left out.
 * </p>
 * <p>
 * A diagram with a focus (an aggregate with its further targets, the targets of a topic or the types of a part)
 * follows the flows of calls between methods, as far as they pass through the focus:
 * </p>
 * <ol>
 * <li>Entry into the focus: every method that calls a focus type, every method of a repository managing a focus
 * aggregate, every method that takes or returns a focus read model, every method of a focus service.</li>
 * <li>Flowing in: every method that calls a method on the flow, also through the interface the called method
 * implements; the commands those methods process.</li>
 * <li>Flowing out: every method called from a focus service or a flow source, also the implementations of a called
 * interface method.</li>
 * <li>The frame of every aggregate shown (root, entities, value objects, implementations of abstract value objects)
 * and the read models the shown services take or return.</li>
 * </ol>
 * <p>
 * Flows run only through services, handlers, repositories and ports; calls on data end there. Aggregates outside the
 * focus are not entered and are named as references when shown types refer to them by identity. Types without a
 * domain role, outside the scope or ignored are never shown. Every method is visited once, so cycles end; the result
 * does not depend on the order of the types in the model.
 * </p>
 */
public final class DiagramContent {

    /** Roles of the types a domain diagram shows. */
    private static final Set<Role> SHOWN = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.VALUE_OBJECT,
        Role.DOMAIN_EVENT, Role.DOMAIN_COMMAND, Role.REPOSITORY, Role.DOMAIN_SERVICE,
        Role.APPLICATION_SERVICE, Role.READ_MODEL, Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE);

    /** Roles of the types flows run through. */
    private static final Set<Role> SERVICES = EnumSet.of(Role.REPOSITORY, Role.DOMAIN_SERVICE,
        Role.APPLICATION_SERVICE, Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE);

    /** Roles of the parts of an aggregate. */
    private static final Set<Role> PARTS = EnumSet.of(Role.ENTITY, Role.VALUE_OBJECT);

    /** Hexagonal roles of adapters: the domain pictures leave them to the adapter diagrams. */
    private static final Set<Role> ADAPTERS = EnumSet.of(Role.PRIMARY_ADAPTER, Role.SECONDARY_ADAPTER);

    /** Relations that make up the frame of an aggregate. */
    private static final Set<RelationKind> FRAME = EnumSet.of(RelationKind.CONTAINS, RelationKind.IDENTIFIED_BY);

    /** Relations of a method with the models it takes or returns; the label is the method. */
    private static final Set<RelationKind> SIGNATURE = EnumSet.of(RelationKind.USES, RelationKind.PROVIDES);

    /**
     * Returns the content of an overview.
     *
     * @param model the model
     * @return the content without focus
     */
    public DiagramScope forOverview(final ArchitectureModel model) {
        final Graph graph = new Graph(Objects.requireNonNull(model, "model"));
        final SortedSet<TypeRef> framed = new TreeSet<>();
        graph.types.stream().filter(graph::isRoot).forEach(root -> framed.addAll(graph.frame(root)));
        final SortedSet<TypeRef> included = new TreeSet<>();
        graph.types.stream().filter(type -> framed.contains(type) || !PARTS.contains(graph.role(type)))
            .forEach(included::add);
        return new DiagramScope(null, included, graph.referencedBy(included));
    }

    /**
     * Returns the content of the diagram of an aggregate.
     *
     * @param model     the model
     * @param root      the aggregate root
     * @param flowsTo   further flow targets of the aggregate, e.g. read models
     * @param flowsFrom flow sources whose outgoing calls are shown
     * @return the content
     */
    public DiagramScope forAggregate(final ArchitectureModel model, final TypeRef root,
            final Collection<TypeRef> flowsTo, final Collection<TypeRef> flowsFrom) {
        final SortedSet<TypeRef> focus = new TreeSet<>(flowsTo);
        focus.add(Objects.requireNonNull(root, "root"));
        return forFocus(model, focus, flowsFrom);
    }

    /**
     * Returns the content of the diagram of a topic.
     *
     * @param model     the model
     * @param targets   flow targets of the topic
     * @param flowsFrom flow sources whose outgoing calls are shown
     * @return the content
     */
    public DiagramScope forTopic(final ArchitectureModel model, final Collection<TypeRef> targets,
            final Collection<TypeRef> flowsFrom) {
        return forFocus(model, targets, flowsFrom);
    }

    /**
     * Returns the content of the diagram of a part of the application: the types assigned to it with a carrying role
     * and the types of other parts on the flows into them.
     *
     * @param model the model
     * @param types types of the part that the diagram centres on
     * @return the content
     */
    public DiagramScope forPart(final ArchitectureModel model, final Collection<TypeRef> types) {
        return forFocus(model, types, Set.of());
    }

    /**
     * Returns the frames of the domain picture of an application without aggregates: every domain type that is no
     * field of another domain type is a root; its frame holds the domain types and enums it reaches through its fields.
     * Application models get frames of their own in the same way. A type reached by several roots stands in the frame
     * of the first root by name.
     *
     * @param model the model
     * @return the members of every frame by root, the root first
     */
    public SortedMap<TypeRef, List<TypeRef>> pictureFrames(final ArchitectureModel model) {
        return new PictureFrames(Objects.requireNonNull(model, "model")).frames;
    }

    /**
     * Returns the content of the diagram of one area of the domain picture, a section of the picture: the frame
     * of the root, the services and ports that take or return one of its types, every service that calls them,
     * directly or indirectly, with their interfaces and implementations, and the commands these services process.
     *
     * @param model the model
     * @param root  root of the frame
     * @return the content; empty for a type that is no root
     */
    public DiagramScope forArea(final ArchitectureModel model, final TypeRef root) {
        final List<TypeRef> members = pictureFrames(Objects.requireNonNull(model, "model"))
            .getOrDefault(root, List.of());
        if (members.isEmpty()) {
            return new DiagramScope(new TreeSet<>(), new TreeSet<>(), new TreeSet<>());
        }
        final PictureServices services = new PictureServices(model);
        final SortedSet<TypeRef> flow = new TreeSet<>(services.touching(members));
        final Deque<TypeRef> open = new ArrayDeque<>(flow);
        while (!open.isEmpty()) {
            for (final TypeRef next : services.callersAndRelatives(open.poll())) {
                if (flow.add(next)) {
                    open.add(next);
                }
            }
        }
        final SortedSet<TypeRef> included = new TreeSet<>(members);
        included.addAll(flow);
        included.addAll(services.commandsOf(flow));
        return new DiagramScope(new TreeSet<>(members), included, new TreeSet<>());
    }

    /**
     * Tells whether the diagram of an area is a section of the domain picture with a use case: it shows at least one
     * command, which only commands processed by a service of the area are.
     *
     * @param model the model
     * @param area  content of the area
     * @return {@code true} if the area shows a command and the use case processing it
     */
    public boolean hasUseCase(final ArchitectureModel model, final DiagramScope area) {
        return area.included().stream().anyMatch(type -> model.rolesOf(type).dddRole()
            .map(role -> role.role() == Role.DOMAIN_COMMAND).orElse(false));
    }

    /**
     * Returns the content of a diagram with focus types and flow sources.
     *
     * @param model     the model
     * @param focus     focus types; types that are not shown are ignored
     * @param flowsFrom flow sources; types that are not shown are ignored
     * @return the content
     */
    public DiagramScope forFocus(final ArchitectureModel model, final Collection<TypeRef> focus,
            final Collection<TypeRef> flowsFrom) {
        final Graph graph = new Graph(Objects.requireNonNull(model, "model"));
        final SortedSet<TypeRef> targets = new TreeSet<>(focus);
        targets.retainAll(graph.types);
        final SortedSet<TypeRef> sources = new TreeSet<>(flowsFrom);
        sources.retainAll(graph.types);

        final SortedSet<Member> inflow = graph.callersOf(graph.entries(targets));
        // Helper classes nested in a service on the flow belong to it when it calls them.
        final SortedSet<Member> outflow = new TreeSet<>();
        inflow.forEach(member -> graph.callees.getOrDefault(member, new TreeSet<>()).stream()
            .filter(callee -> callee.type().qualifiedName().startsWith(member.type().qualifiedName() + "$"))
            .forEach(outflow::add));
        for (final TypeRef type : targets) {
            if (graph.isService(type)) {
                outflow.addAll(graph.calledFrom(graph.members(type)));
            }
        }
        for (final TypeRef source : sources) {
            outflow.addAll(graph.calledFrom(graph.members(source)));
        }

        final SortedSet<TypeRef> included = new TreeSet<>(targets);
        included.addAll(sources);
        for (final Member member : inflow) {
            included.add(member.type());
            included.addAll(graph.commands.getOrDefault(member, new TreeSet<>()));
        }
        outflow.forEach(member -> included.add(member.type()));
        included.removeIf(type -> graph.isRoot(type) && !targets.contains(type) && !sources.contains(type));

        final SortedSet<TypeRef> shown = new TreeSet<>(included);
        included.stream().filter(graph::isService)
            .forEach(type -> shown.addAll(graph.readModels.getOrDefault(type, new TreeSet<>())));
        included.stream().filter(graph::isRoot).forEach(root -> shown.addAll(graph.frame(root)));
        // Read models that the methods on the flow create or call stand next to them.
        graph.callersOfType.forEach((type, callers) -> {
            if (graph.role(type) == Role.READ_MODEL && callers.stream().anyMatch(inflow::contains)) {
                shown.add(type);
            }
        });
        // Read models contained in a shown read model stand next to it.
        final Deque<TypeRef> readModels = new ArrayDeque<>(shown.stream().filter(type -> graph.role(type) == Role.READ_MODEL)
            .toList());
        while (!readModels.isEmpty()) {
            for (final FieldInfo field : model.types().get(readModels.poll()).fields()) {
                if (graph.types.contains(field.type()) && graph.role(field.type()) == Role.READ_MODEL
                        && shown.add(field.type())) {
                    readModels.add(field.type());
                }
            }
        }
        // Read models that refer to a shown aggregate by identity stand next to it.
        graph.references.forEach((type, aggregates) -> {
            if (graph.role(type) == Role.READ_MODEL && aggregates.stream().anyMatch(included::contains)) {
                shown.add(type);
            }
        });
        final SortedSet<TypeRef> referenced = graph.referencedBy(shown);
        referenced.removeAll(shown);
        return new DiagramScope(targets, shown, referenced);
    }

    /**
     * Method of a type, the node of the flows.
     *
     * @param type   the type
     * @param method name of the method
     */
    private record Member(TypeRef type, String method) implements Comparable<Member> {

        @Override
        public int compareTo(final Member other) {
            final int byType = type.compareTo(other.type);
            return byType != 0 ? byType : method.compareTo(other.method);
        }
    }

    /** Calls between the methods of the shown types, frames and references of the aggregates. */
    /**
     * Tells whether a type is an adapter by its hexagonal role. An adapter may carry the DDD role of the port it
     * implements, e.g. with the inheritance of roles; the domain pictures still leave it out.
     */
    private static boolean adapter(final ArchitectureModel model, final TypeRef type) {
        return model.rolesOf(type).hexagonalRole().map(role -> ADAPTERS.contains(role.role())).orElse(false);
    }

    private static final class Graph {

        private final ArchitectureModel model;
        private final SortedSet<TypeRef> types = new TreeSet<>();
        private final Map<Member, SortedSet<Member>> callers = new TreeMap<>();
        private final Map<Member, SortedSet<Member>> callees = new TreeMap<>();
        private final Map<Member, SortedSet<TypeRef>> commands = new TreeMap<>();
        private final Map<TypeRef, SortedSet<Member>> callersOfType = new TreeMap<>();
        private final Map<TypeRef, SortedSet<Member>> signatures = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> managers = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> implementations = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> supertypes = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> parts = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> references = new TreeMap<>();
        private final Map<TypeRef, SortedSet<TypeRef>> readModels = new TreeMap<>();

        Graph(final ArchitectureModel model) {
            this.model = model;
            model.roles().keySet().stream().filter(this::shown).forEach(types::add);
            for (final Relation relation : model.relations()) {
                if (types.contains(relation.from()) && types.contains(relation.to())) {
                    add(relation);
                }
            }
            for (final TypeRef type : types) {
                if (!isService(type)) {
                    continue;
                }
                for (final MethodInfo method : model.types().get(type).methods()) {
                    final Member caller = new Member(type, method.name());
                    for (final CallSite call : method.calls()) {
                        if (call.owner().equals(type)) {
                            // Calls within the type, e.g. of a private helper, keep the flow.
                            link(caller, new Member(type, call.method()));
                            continue;
                        }
                        if (!types.contains(call.owner())) {
                            continue;
                        }
                        callersOfType.computeIfAbsent(call.owner(), key -> new TreeSet<>()).add(caller);
                        if (isService(call.owner())) {
                            final Member callee = new Member(call.owner(), call.method());
                            link(caller, callee);
                            // A call through an interface reaches the implementations of the method.
                            implementations.getOrDefault(call.owner(), new TreeSet<>())
                                .forEach(implementation -> link(caller, new Member(implementation, call.method())));
                        }
                    }
                }
            }
        }

        private void add(final Relation relation) {
            final TypeRef from = relation.from();
            final TypeRef to = relation.to();
            switch (relation.kind()) {
                case PROCESSES -> commands.computeIfAbsent(new Member(to, relation.label()),
                    key -> new TreeSet<>()).add(from);
                case MANAGES -> managers.computeIfAbsent(to, key -> new TreeSet<>()).add(from);
                case IMPLEMENTS -> {
                    if (PARTS.contains(role(to)) && PARTS.contains(role(from))) {
                        // Implementations of an abstract value object or entity belong to the frame of their supertype.
                        parts.computeIfAbsent(to, key -> new TreeSet<>()).add(from);
                    } else {
                        implementations.computeIfAbsent(to, key -> new TreeSet<>()).add(from);
                        supertypes.computeIfAbsent(from, key -> new TreeSet<>()).add(to);
                    }
                }
                case CONTAINS, IDENTIFIED_BY -> parts.computeIfAbsent(from, key -> new TreeSet<>()).add(to);
                case REFERENCES_BY_ID -> references.computeIfAbsent(from, key -> new TreeSet<>()).add(to);
                default -> {
                    if (SIGNATURE.contains(relation.kind()) && isService(from)) {
                        signatures.computeIfAbsent(to, key -> new TreeSet<>()).add(new Member(from, relation.label()));
                        if (role(to) == Role.READ_MODEL) {
                            readModels.computeIfAbsent(from, key -> new TreeSet<>()).add(to);
                        }
                    }
                }
            }
        }

        private void link(final Member caller, final Member callee) {
            callers.computeIfAbsent(callee, key -> new TreeSet<>()).add(caller);
            callees.computeIfAbsent(caller, key -> new TreeSet<>()).add(callee);
        }

        /** Methods through which flows enter the focus types. */
        SortedSet<Member> entries(final Collection<TypeRef> targets) {
            final SortedSet<Member> entries = new TreeSet<>();
            for (final TypeRef target : targets) {
                entries.addAll(callersOfType.getOrDefault(target, new TreeSet<>()));
                entries.addAll(signatures.getOrDefault(target, new TreeSet<>()));
                managers.getOrDefault(target, new TreeSet<>()).forEach(repository -> entries.addAll(members(repository)));
                if (isService(target)) {
                    entries.addAll(members(target));
                }
            }
            return entries;
        }

        /** All methods of a type and, for a service, of its implementations. */
        SortedSet<Member> members(final TypeRef type) {
            final SortedSet<Member> members = new TreeSet<>();
            model.types().get(type).methods().forEach(method -> members.add(new Member(type, method.name())));
            return members;
        }

        /** The given methods and all methods that call them, directly or indirectly. */
        SortedSet<Member> callersOf(final Collection<Member> start) {
            final SortedSet<Member> visited = new TreeSet<>(start);
            final Deque<Member> open = new ArrayDeque<>(start);
            while (!open.isEmpty()) {
                final Member member = open.poll();
                final SortedSet<Member> next = new TreeSet<>(callers.getOrDefault(member, new TreeSet<>()));
                // The method also implements the method of its interfaces, which callers may use instead.
                supertypes.getOrDefault(member.type(), new TreeSet<>())
                    .forEach(supertype -> next.add(new Member(supertype, member.method())));
                for (final Member caller : next) {
                    if (visited.add(caller)) {
                        open.add(caller);
                    }
                }
            }
            return visited;
        }

        /** All methods called from the given methods, directly or indirectly. */
        SortedSet<Member> calledFrom(final Collection<Member> start) {
            final SortedSet<Member> visited = new TreeSet<>(start);
            final Deque<Member> open = new ArrayDeque<>(start);
            while (!open.isEmpty()) {
                for (final Member callee : callees.getOrDefault(open.poll(), new TreeSet<>())) {
                    if (visited.add(callee)) {
                        open.add(callee);
                    }
                }
            }
            return visited;
        }

        /** The root and its entities and value objects, also indirectly contained. */
        SortedSet<TypeRef> frame(final TypeRef root) {
            final SortedSet<TypeRef> members = new TreeSet<>();
            final Deque<TypeRef> open = new ArrayDeque<>();
            open.add(root);
            while (!open.isEmpty()) {
                final TypeRef type = open.poll();
                if (members.add(type)) {
                    parts.getOrDefault(type, new TreeSet<>()).stream()
                        .filter(part -> types.contains(part) && !isRoot(part)).forEach(open::add);
                }
            }
            return members;
        }

        SortedSet<TypeRef> referencedBy(final Collection<TypeRef> shown) {
            final SortedSet<TypeRef> result = new TreeSet<>();
            shown.forEach(type -> result.addAll(references.getOrDefault(type, new TreeSet<>())));
            return result;
        }

        boolean isRoot(final TypeRef type) {
            return role(type) == Role.AGGREGATE_ROOT;
        }

        boolean isService(final TypeRef type) {
            return SERVICES.contains(role(type));
        }

        Role role(final TypeRef type) {
            return model.rolesOf(type).dddRole().map(ResolvedRole::role).orElse(null);
        }

        private boolean shown(final TypeRef type) {
            final Scope scope = model.scope();
            final TypeInfo info = model.types().get(type);
            return info != null && SHOWN.contains(role(type)) && !adapter(model, type) && !scope.isIgnored(type)
                && (scope.packages().isEmpty() || scope.requiresRole(type));
        }
    }

    /** Services and ports of the domain picture and the edges between them, the same as the picture draws them. */
    private static final class PictureServices {

        /** Roles of the boxes the picture draws as services and ports. */
        private static final Set<Role> BOXES = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
            Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE, Role.REPOSITORY, Role.PRIMARY_PORT, Role.SECONDARY_PORT,
            Role.PORT);

        /** Roles of the boxes that process commands. */
        private static final Set<Role> PROCESSING = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
            Role.QUERY_HANDLER, Role.PRIMARY_PORT);

        private final ArchitectureModel model;
        private final SortedSet<TypeRef> services = new TreeSet<>();

        PictureServices(final ArchitectureModel model) {
            this.model = model;
            model.roles().keySet().stream().filter(type -> model.types().containsKey(type)
                && !model.scope().isIgnored(type) && BOXES.contains(role(type)) && !adapter(model, type))
                .forEach(services::add);
        }

        /** Services and ports with a public method that takes or returns one of the given types. */
        SortedSet<TypeRef> touching(final Collection<TypeRef> types) {
            final SortedSet<TypeRef> result = new TreeSet<>();
            for (final TypeRef service : services) {
                for (final MethodInfo method : model.types().get(service).methods()) {
                    if (method.publicMethod() && types.stream().anyMatch(type -> method.parameterTypes()
                        .contains(type) || returns(method, type))) {
                        result.add(service);
                    }
                }
            }
            return result;
        }

        /**
         * Services calling the given one through a field, and its interfaces and implementations among the services,
         * which the picture draws as one box or connects by inheritance.
         */
        SortedSet<TypeRef> callersAndRelatives(final TypeRef service) {
            final SortedSet<TypeRef> result = new TreeSet<>();
            model.types().get(service).supertypes().stream().filter(services::contains).forEach(result::add);
            for (final TypeRef other : services) {
                final TypeInfo candidate = model.types().get(other);
                if (candidate.supertypes().contains(service)
                        || candidate.fields().stream().anyMatch(field -> field.type().equals(service))) {
                    result.add(other);
                }
            }
            return result;
        }

        /** Commands processed by the public methods of the given services. */
        SortedSet<TypeRef> commandsOf(final Collection<TypeRef> flow) {
            final SortedSet<TypeRef> result = new TreeSet<>();
            for (final TypeRef service : flow) {
                final boolean processing = PROCESSING.contains(role(service)) || model.types().get(service)
                    .supertypes().stream().filter(flow::contains).anyMatch(type -> PROCESSING.contains(role(type)));
                if (!processing) {
                    continue;
                }
                model.types().get(service).methods().stream().filter(MethodInfo::publicMethod)
                    .flatMap(method -> method.parameterTypes().stream())
                    .filter(parameter -> model.types().containsKey(parameter) && !model.scope().isIgnored(parameter)
                        && model.rolesOf(parameter).dddRole().map(role -> role.role() == Role.DOMAIN_COMMAND)
                            .orElse(false))
                    .forEach(result::add);
            }
            return result;
        }

        private static boolean returns(final MethodInfo method, final TypeRef type) {
            final String declared = method.declaredReturnType() != null ? method.declaredReturnType()
                : method.returnType().qualifiedName();
            return java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(type.qualifiedName())
                + "\\b").matcher(declared).find();
        }

        /** The role the picture draws a type with: the DDD role, else the hexagonal role. */
        private Role role(final TypeRef type) {
            final var roles = model.rolesOf(type);
            return roles.dddRole().map(ResolvedRole::role)
                .orElseGet(() -> roles.hexagonalRole().map(ResolvedRole::role).orElse(null));
        }
    }

    /** Frames of the domain picture, the same as the picture draws them. */
    private static final class PictureFrames {

        private static final Set<Role> DOMAIN = EnumSet.of(Role.VALUE_OBJECT, Role.DOMAIN_EVENT, Role.IDENTITY,
            Role.ENTITY);

        private final ArchitectureModel model;
        private final Map<TypeRef, TypeRef> frameOf = new java.util.LinkedHashMap<>();
        private final SortedMap<TypeRef, List<TypeRef>> frames = new TreeMap<>();

        PictureFrames(final ArchitectureModel model) {
            this.model = model;
            // The domain first, so that application models refer to its frames instead of holding its types.
            group(dataWith(DOMAIN));
            group(dataWith(EnumSet.of(Role.APPLICATION_MODEL)));
            model.roles().keySet().stream().filter(this::isEnum)
                .filter(type -> model.rolesOf(type).dddRole()
                    .map(role -> DOMAIN.contains(role.role()) || role.role() == Role.APPLICATION_MODEL).orElse(false))
                .sorted(java.util.Comparator.comparing(PictureFrames::name)).forEach(type -> assign(type, Set.of()));
        }

        private void group(final Set<TypeRef> group) {
            final Set<TypeRef> contained = new java.util.HashSet<>();
            for (final TypeRef type : group) {
                model.types().get(type).fields().stream().map(FieldInfo::type)
                    .filter(target -> !target.equals(type) && group.contains(target)).forEach(contained::add);
            }
            group.stream().filter(type -> !contained.contains(type))
                .sorted(java.util.Comparator.comparing(PictureFrames::name)).forEach(root -> assign(root, group));
            group.stream().sorted(java.util.Comparator.comparing(PictureFrames::name))
                .forEach(type -> assign(type, group));
        }

        private Set<TypeRef> dataWith(final Set<Role> roles) {
            return new TreeSet<>(model.roles().keySet().stream()
                .filter(type -> !isEnum(type) && model.rolesOf(type).dddRole()
                    .map(role -> roles.contains(role.role())).orElse(false))
                .toList());
        }

        private void assign(final TypeRef root, final Set<TypeRef> data) {
            if (frameOf.containsKey(root)) {
                return;
            }
            final List<TypeRef> members = new java.util.ArrayList<>();
            final Deque<TypeRef> open = new ArrayDeque<>(List.of(root));
            while (!open.isEmpty()) {
                final TypeRef type = open.poll();
                if (frameOf.containsKey(type)) {
                    continue;
                }
                frameOf.put(type, root);
                members.add(type);
                if (!isEnum(type)) {
                    model.types().get(type).fields().stream().map(FieldInfo::type)
                        .filter(target -> data.contains(target) || isEnum(target)).forEach(open::add);
                }
            }
            frames.put(root, List.copyOf(members));
        }

        private boolean isEnum(final TypeRef type) {
            final TypeInfo info = model.types().get(type);
            return info != null && info.kind() == de.kimmlingen.dddlens.domain.model.TypeKind.ENUM
                && !model.scope().isIgnored(type);
        }

        private static String name(final TypeRef type) {
            final String qualified = type.qualifiedName();
            return qualified.substring(Math.max(qualified.lastIndexOf('.'), qualified.lastIndexOf('$')) + 1);
        }
    }
}
