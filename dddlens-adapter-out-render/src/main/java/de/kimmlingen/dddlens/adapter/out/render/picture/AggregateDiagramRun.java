package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.DiagramScope;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Builds one domain diagram with aggregates (overview, aggregate, topic, part) from the model and the content the
 * flow rule determined.
 *
 * <ul>
 * <li>Every aggregate shown is a frame with its root, the entities and value objects it contains and the
 * implementations of its abstract value objects; a value object contained by several aggregates stands in each of
 * their frames.</li>
 * <li>An interface of a service with its only implementation shown is one box named after the interface; labels name
 * the implementation, as it holds the code.</li>
 * <li>Edges: services using services ({@code ->}), commands into their service ({@code <<is processed by>>}),
 * repositories to their aggregate ({@code -->}), calls ({@code <<calls>>}, at most three methods, then {@code …}),
 * read models returned ({@code <<provides>>}), references by identity between aggregates ({@code <<id-ref>>}) and the
 * declared data links.</li>
 * <li>Boxes, members and edges are created in a fixed order: by name, signature and kind.</li>
 * </ul>
 */
final class AggregateDiagramRun {

    private static final Set<Role> SERVICES = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE, Role.REPOSITORY);

    private static final Set<Role> MERGED = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.PRIMARY_PORT);

    private static final Set<Role> PARTS = EnumSet.of(Role.ENTITY, Role.VALUE_OBJECT);

    private static final Set<Role> MEMBERS = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.VALUE_OBJECT);

    private static final Map<Role, String[]> STYLES = Map.ofEntries(
        Map.entry(Role.AGGREGATE_ROOT, new String[] {"AR", "AggregateRoot"}),
        Map.entry(Role.ENTITY, new String[] {"E", "Entity"}),
        Map.entry(Role.VALUE_OBJECT, new String[] {"VO", "ValueObject"}),
        Map.entry(Role.IDENTITY, new String[] {"I", "Identity"}),
        Map.entry(Role.DOMAIN_EVENT, new String[] {"DE", "DomainEvent"}),
        Map.entry(Role.READ_MODEL, new String[] {"RM", "ReadModel"}),
        Map.entry(Role.APPLICATION_MODEL, new String[] {"APM", "ApplicationModel"}),
        Map.entry(Role.APPLICATION_SERVICE, new String[] {"AS", "ApplicationService"}),
        Map.entry(Role.DOMAIN_SERVICE, new String[] {"DS", "DomainService"}),
        Map.entry(Role.QUERY_HANDLER, new String[] {"QH", "QueryHandler"}),
        Map.entry(Role.OUTBOUND_SERVICE, new String[] {"OS", "OutboundService"}),
        Map.entry(Role.REPOSITORY, new String[] {"R", "Repository"}));

    private static final int LISTED_CALLS = 3;

    /** Methods every object has; they say nothing about the domain. */
    private static final Set<String> OBJECT_METHODS = Set.of("equals", "hashCode", "toString");

    /** Data types: calls to them are no flows between parts of the diagram. */
    private static final Set<Role> DATA = EnumSet.of(Role.DOMAIN_COMMAND, Role.READ_MODEL, Role.DOMAIN_EVENT,
        Role.APPLICATION_MODEL, Role.IDENTITY);

    private final ArchitectureModel model;
    private final DiagramScope scope;
    private final DomainDiagramBuilder.Options options;
    private final DomainDiagramBuilder.EdgeTexts texts;
    private final Map<TypeRef, TypeRef> mergedInto = new TreeMap<>();
    private final Map<TypeRef, List<TypeRef>> frames = new TreeMap<>(Comparator.comparing(AggregateDiagramRun::name)
        .thenComparing(TypeRef::qualifiedName));
    private final Map<TypeRef, TypeRef> firstFrameOf = new TreeMap<>();

    AggregateDiagramRun(final ArchitectureModel model, final DiagramScope scope,
            final DomainDiagramBuilder.Options options, final DomainDiagramBuilder.EdgeTexts texts) {
        this.model = model;
        this.scope = scope;
        this.options = options;
        this.texts = texts;
    }

    ClassDiagram build() {
        mergeImplementations();
        buildFrames();
        final List<Item> items = new ArrayList<>();
        looseBoxes().forEach(type -> items.add(box(id(type), type, implementation(type))));
        frames.forEach((root, members) -> items.add(frame(root, members)));
        items.addAll(edges());
        return new ClassDiagram(ClassDiagram.Family.DOMAIN, options.aggregatesLeft()
            ? Layout.aggregatesLeft(options.layoutHint()) : Layout.DOWN, items);
    }

    // --- boxes and frames -------------------------------------------------------------------------------------

    /** Merges every shown service interface with its only shown implementation. */
    private void mergeImplementations() {
        for (final TypeRef type : scope.included()) {
            if (info(type).kind() != TypeKind.INTERFACE || !MERGED.contains(role(type))) {
                continue;
            }
            final List<TypeRef> implementations = scope.included().stream()
                .filter(candidate -> info(candidate).kind() == TypeKind.CLASS
                    && info(candidate).supertypes().contains(type) && SERVICES.contains(role(candidate)))
                .toList();
            if (implementations.size() == 1) {
                mergedInto.put(implementations.getFirst(), type);
            }
        }
    }

    /** Assigns the root, its parts and the implementations of abstract parts to the frame of every root shown. */
    private void buildFrames() {
        final Map<TypeRef, SortedSet<TypeRef>> parts = new TreeMap<>();
        for (final Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.CONTAINS) {
                parts.computeIfAbsent(relation.from(), key -> new TreeSet<>()).add(relation.to());
            } else if (relation.kind() == RelationKind.IMPLEMENTS && PARTS.contains(role(relation.from()))
                    && PARTS.contains(role(relation.to()))) {
                parts.computeIfAbsent(relation.to(), key -> new TreeSet<>()).add(relation.from());
            }
        }
        for (final TypeRef root : scope.included()) {
            if (role(root) != Role.AGGREGATE_ROOT) {
                continue;
            }
            final SortedSet<TypeRef> members = new TreeSet<>();
            final Deque<TypeRef> open = new ArrayDeque<>(List.of(root));
            while (!open.isEmpty()) {
                final TypeRef type = open.poll();
                if (members.add(type)) {
                    parts.getOrDefault(type, new TreeSet<>()).stream()
                        .filter(part -> scope.shows(part) && role(part) != Role.AGGREGATE_ROOT).forEach(open::add);
                }
            }
            final List<TypeRef> ordered = new ArrayList<>(List.of(root));
            members.stream().filter(member -> !member.equals(root)).sorted(byName()).forEach(ordered::add);
            frames.put(root, ordered);
        }
        frames.forEach((root, members) -> members.forEach(member -> firstFrameOf.putIfAbsent(member, root)));
    }

    private List<TypeRef> looseBoxes() {
        final List<TypeRef> loose = scope.included().stream()
            .filter(type -> !firstFrameOf.containsKey(type) && !mergedInto.containsKey(type)).toList();
        final List<TypeRef> ordered = new ArrayList<>();
        loose.stream().filter(type -> role(type) == Role.DOMAIN_COMMAND).sorted(byName()).forEach(ordered::add);
        loose.stream().filter(type -> SERVICES.contains(role(type)) || MERGED.contains(role(type)))
            .sorted(byName()).forEach(ordered::add);
        loose.stream().filter(type -> !ordered.contains(type)).sorted(byName()).forEach(ordered::add);
        return ordered;
    }

    private Frame frame(final TypeRef root, final List<TypeRef> members) {
        final String frame = frameId(root);
        final List<Item> content = new ArrayList<>();
        members.forEach(member -> content.add(box(frame + "/" + member.qualifiedName(), member, member)));
        final List<Edge> edges = new ArrayList<>();
        for (final TypeRef member : members) {
            for (final FieldInfo field : info(member).fields()) {
                final Relation contains = new Relation(member, field.type(), RelationKind.CONTAINS, field.name(),
                    field.cardinality());
                if (members.contains(field.type()) && model.relations().contains(contains)) {
                    edges.add(new Edge(frame + "/" + member.qualifiedName(), frame + "/" + field.type()
                        .qualifiedName(), Edge.Kind.CONTAINS, field.name(), field.cardinality()));
                }
            }
            for (final TypeRef supertype : info(member).supertypes()) {
                if (members.contains(supertype)) {
                    edges.add(new Edge(frame + "/" + member.qualifiedName(), frame + "/" + supertype.qualifiedName(),
                        Edge.Kind.INHERITS, null));
                }
            }
        }
        content.addAll(edges);
        return new Frame(frame, name(root), "AF", "Aggregate", content);
    }

    private Box box(final String id, final TypeRef type, final TypeRef origin) {
        final String[] style = style(type);
        final Role role = role(type);
        final List<List<String>> compartments;
        if (info(type).kind() == TypeKind.ENUM) {
            compartments = List.of(options.fields() ? info(type).enumConstants() : List.of());
        } else if (SERVICES.contains(role) || MERGED.contains(role)) {
            compartments = List.of(methods(type));
        } else if (MEMBERS.contains(role)) {
            compartments = List.of(fields(type), methods(type));
        } else {
            compartments = List.of(fields(type));
        }
        return new Box(id, name(type), style[0], style[1], compartments, null, origin.qualifiedName());
    }

    private List<String> fields(final TypeRef type) {
        if (!options.fields()) {
            return List.of();
        }
        return info(type).fields().stream()
            .map(field -> field.name() + ": " + DomainDiagramBuilder.simplify(field.declaredType())).toList();
    }

    private List<String> methods(final TypeRef type) {
        if (!options.methods()) {
            return List.of();
        }
        final Set<String> accessors = new java.util.HashSet<>();
        for (final FieldInfo field : info(type).fields()) {
            final String capitalized = Character.toUpperCase(field.name().charAt(0)) + field.name().substring(1);
            accessors.addAll(List.of(field.name(), "get" + capitalized, "is" + capitalized));
        }
        return info(type).methods().stream().filter(MethodInfo::publicMethod)
            .filter(method -> !method.name().startsWith("<") && !OBJECT_METHODS.contains(method.name()))
            .filter(method -> !method.parameterTypes().isEmpty() || !accessors.contains(method.name()))
            .sorted(Comparator.comparing(MethodInfo::name).thenComparing(method -> method.parameterTypes().toString()))
            .map(method -> "+ " + DomainDiagramBuilder.simplify(method.declaredReturnType()) + " " + method.name()
                + "(" + String.join(", ", method.parameterTypes().stream()
                    .map(parameter -> DomainDiagramBuilder.simplify(parameter.qualifiedName())).toList()) + ")")
            .distinct().toList();
    }

    // --- edges ------------------------------------------------------------------------------------------------

    private List<Edge> edges() {
        final Map<String, Edge> uses = new TreeMap<>();
        final Map<String, SortedSet<String>> processed = new TreeMap<>();
        final Map<String, SortedSet<String>> provided = new TreeMap<>();
        final Map<String, SortedSet<String>> calls = new TreeMap<>();
        final Map<String, Edge> others = new TreeMap<>();
        for (final Relation relation : model.relations()) {
            final TypeRef from = relation.from();
            final TypeRef to = relation.to();
            if (!scope.shows(from) || !scope.shows(to)) {
                continue;
            }
            switch (relation.kind()) {
                case USES -> {
                    if (isService(to) && !end(from).equals(end(to))) {
                        uses.putIfAbsent(end(from) + " " + end(to), new Edge(end(from), end(to), Edge.Kind.CALLS,
                            null));
                    }
                }
                case PROCESSES -> {
                    if (!mergedInto.containsValue(to) || !scope.shows(implementationOf(to))) {
                        processed.computeIfAbsent(end(from) + "\n" + end(to), key -> new TreeSet<>())
                            .add(name(to) + "." + relation.label());
                    }
                }
                case PROVIDES -> {
                    if (role(to) == Role.READ_MODEL && !mergedInto.containsValue(from)) {
                        provided.computeIfAbsent(end(from) + "\n" + end(to), key -> new TreeSet<>())
                            .add(name(from) + "." + relation.label());
                    }
                }
                case MANAGES -> others.put("1 " + end(from) + " " + end(to), new Edge(end(from), end(to),
                    Edge.Kind.DEPENDS, null));
                case REFERENCES_BY_ID -> {
                    // Also a reference of an aggregate to itself, e.g. to its parent.
                    for (final String start : ends(from)) {
                        others.put("2 " + start + " " + end(to) + " " + relation.label(), new Edge(start, end(to),
                            Edge.Kind.DEPENDS, "<<id-ref>> " + name(from) + "." + relation.label()));
                    }
                }
                case READS_FROM, WRITES_TO, PROJECTED_FROM -> others.put("3 " + end(from) + " " + end(to) + " "
                    + relation.kind(), new Edge(end(from), end(to), Edge.Kind.DEPENDS, text(relation.kind())));
                case IMPLEMENTS -> {
                    if (!PARTS.contains(role(from)) && !end(from).equals(end(to))) {
                        others.put("4 " + end(from) + " " + end(to), new Edge(end(from), end(to), Edge.Kind.INHERITS,
                            null));
                    }
                }
                default -> {
                }
            }
        }
        provides(provided);
        compositions(others);
        for (final TypeRef caller : scope.included()) {
            if (!isService(caller)) {
                continue;
            }
            for (final MethodInfo method : info(caller).methods()) {
                for (final CallSite call : method.calls()) {
                    final TypeRef owner = call.owner();
                    if (!scope.shows(owner) || owner.equals(caller) || call.method().startsWith("<")
                            || DATA.contains(role(owner)) || info(owner).kind() == TypeKind.ENUM
                            || end(owner).equals(end(caller)) || uses.containsKey(end(caller) + " " + end(owner))) {
                        continue;
                    }
                    calls.computeIfAbsent(end(caller) + "\n" + end(owner), key -> new TreeSet<>())
                        .add(name(owner) + "." + call.method());
                }
            }
        }
        final List<Edge> edges = new ArrayList<>(uses.values());
        processed.forEach((ends, labels) -> edges.add(labelled(ends, "<<is processed by>> ", labels)));
        provided.forEach((ends, labels) -> edges.add(labelled(ends, "<<provides>> ", labels)));
        calls.forEach((ends, labels) -> edges.add(labelled(ends, "<<calls>> ", labels)));
        edges.addAll(others.values());
        return edges;
    }

    /**
     * Collects the read models every shown service returns, from all its methods, also those that are not public.
     */
    private void provides(final Map<String, SortedSet<String>> provided) {
        final List<TypeRef> readModels = scope.included().stream().filter(type -> role(type) == Role.READ_MODEL)
            .toList();
        for (final TypeRef service : scope.included()) {
            if (!isService(service) || mergedInto.containsValue(service)) {
                continue;
            }
            for (final MethodInfo method : info(service).methods()) {
                if (method.name().startsWith("<") || method.name().startsWith("lambda$")) {
                    continue;
                }
                for (final TypeRef readModel : readModels) {
                    if (method.returnType().equals(readModel) || java.util.regex.Pattern.compile("\\b"
                            + java.util.regex.Pattern.quote(readModel.qualifiedName()) + "\\b")
                            .matcher(method.declaredReturnType()).find()) {
                        provided.computeIfAbsent(end(service) + "\n" + end(readModel), key -> new TreeSet<>())
                            .add(name(service) + "." + method.name());
                    }
                }
            }
        }
    }

    /**
     * Adds the parts of read models: fields of a shown read model on another shown read model outside the frames.
     */
    private void compositions(final Map<String, Edge> others) {
        for (final TypeRef readModel : scope.included()) {
            if (role(readModel) != Role.READ_MODEL) {
                continue;
            }
            for (final FieldInfo field : info(readModel).fields()) {
                final TypeRef part = field.type();
                if (!part.equals(readModel) && scope.shows(part) && role(part) == Role.READ_MODEL) {
                    others.put("0 " + end(readModel) + " " + end(part) + " " + field.name(), new Edge(end(readModel),
                        end(part), Edge.Kind.CONTAINS, field.name(), field.cardinality()));
                }
            }
        }
    }

    private static Edge labelled(final String ends, final String prefix, final SortedSet<String> labels) {
        final String[] parts = ends.split("\n");
        final List<String> listed = labels.stream().limit(LISTED_CALLS).toList();
        return new Edge(parts[0], parts[1], Edge.Kind.DEPENDS, prefix + String.join(", ", listed)
            + (labels.size() > LISTED_CALLS ? ", …" : ""));
    }

    private String text(final RelationKind kind) {
        return switch (kind) {
            case READS_FROM -> texts.readsFrom();
            case WRITES_TO -> texts.writesTo();
            default -> texts.projectedFrom();
        };
    }

    /** Key of the box or frame an edge at a type ends at: its frame, its merged box or its own box. */
    private String end(final TypeRef type) {
        if (firstFrameOf.containsKey(type)) {
            return frameId(firstFrameOf.get(type));
        }
        return id(mergedInto.getOrDefault(type, type));
    }

    /** Keys of all frames holding a type, or of its box. */
    private List<String> ends(final TypeRef type) {
        final List<String> ends = new ArrayList<>();
        frames.forEach((root, members) -> {
            if (members.contains(type)) {
                ends.add(frameId(root));
            }
        });
        return ends.isEmpty() ? List.of(end(type)) : ends;
    }

    private TypeRef implementation(final TypeRef type) {
        return mergedInto.entrySet().stream().filter(entry -> entry.getValue().equals(type))
            .map(Map.Entry::getKey).findFirst().orElse(type);
    }

    private TypeRef implementationOf(final TypeRef type) {
        return implementation(type);
    }

    private boolean isService(final TypeRef type) {
        return SERVICES.contains(role(type)) || MERGED.contains(role(type));
    }

    private String[] style(final TypeRef type) {
        if (info(type).kind() == TypeKind.ENUM) {
            return new String[] {"V", "Enum"};
        }
        final Role role = role(type);
        if (role == Role.DOMAIN_COMMAND) {
            return model.rolesOf(type).dddRole().map(ResolvedRole::details).map(details -> details.query())
                .orElse(false) ? new String[] {"DC", "Query"} : new String[] {"DC", "DomainCommand"};
        }
        return STYLES.getOrDefault(role, new String[] {"PT", "Port"});
    }

    private Role role(final TypeRef type) {
        return model.rolesOf(type).dddRole().map(ResolvedRole::role)
            .or(() -> model.rolesOf(type).hexagonalRole().map(ResolvedRole::role)).orElse(null);
    }

    private TypeInfo info(final TypeRef type) {
        return model.types().get(type);
    }

    private static Comparator<TypeRef> byName() {
        return Comparator.comparing(AggregateDiagramRun::name).thenComparing(TypeRef::qualifiedName);
    }

    private static String id(final TypeRef type) {
        return type.qualifiedName();
    }

    private static String frameId(final TypeRef root) {
        return "frame:" + root.qualifiedName();
    }

    /**
     * Returns the binary simple name of a type, nested types with {@code $}, as DomainLifeCycles names them.
     *
     * @param type the type
     * @return the name
     */
    static String name(final TypeRef type) {
        final String qualified = type.qualifiedName();
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }
}
