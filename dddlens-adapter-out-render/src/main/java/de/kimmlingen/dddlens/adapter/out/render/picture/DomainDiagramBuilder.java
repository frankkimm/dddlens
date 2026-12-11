package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.DiagramScope;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Builds the domain picture of an application without aggregates as class diagram, with the domain in the centre:
 *
 * <ul>
 * <li>Every domain type (value object, entity, identity, event) that is no field of another domain type is a root and
 * gets a frame like an aggregate. The frame holds the root and all domain types and enums it reaches through its
 * fields; a type shared by several roots stands in the frame of the first root by name, the other frames refer to
 * it.</li>
 * <li>Application models get frames of their own in the same way, holding only application models and enums; they
 * refer to the frames of the domain types they hold and never pull them into their frame.</li>
 * <li>Read models stand outside the frames; their fields lead to other read models (part of) and to frames.</li>
 * <li>An interface of an application or domain service and its only implementation (e.g. use case and handler) form
 * one box named after the interface; its dependencies come from the implementation.</li>
 * <li>Commands lead into the application service ({@code <<is processed by>> Implementation.method}); services and
 * ports lead to the model with {@code <<provides>>} (return types) and {@code <<uses>>} (parameters); fields of
 * services pointing to services and ports are calls.</li>
 * </ul>
 *
 * <p>Adapters are left to the adapter diagrams.
 */
public final class DomainDiagramBuilder {

    private static final Map<Role, String[]> DATA = Map.of(
        Role.VALUE_OBJECT, new String[] {"VO", "ValueObject"},
        Role.READ_MODEL, new String[] {"RM", "ReadModel"},
        Role.APPLICATION_MODEL, new String[] {"APM", "ApplicationModel"},
        Role.DOMAIN_EVENT, new String[] {"DE", "DomainEvent"},
        Role.IDENTITY, new String[] {"I", "Identity"},
        Role.ENTITY, new String[] {"E", "Entity"});

    /** Roles of the domain types that form the frames in the centre. */
    private static final Set<Role> DOMAIN = Set.of(Role.VALUE_OBJECT, Role.DOMAIN_EVENT, Role.IDENTITY,
        Role.ENTITY);

    private static final Map<Role, String[]> SERVICES = Map.of(
        Role.APPLICATION_SERVICE, new String[] {"AS", "ApplicationService"},
        Role.DOMAIN_SERVICE, new String[] {"DS", "DomainService"},
        Role.QUERY_HANDLER, new String[] {"QH", "QueryHandler"},
        Role.OUTBOUND_SERVICE, new String[] {"OS", "OutboundService"},
        Role.REPOSITORY, new String[] {"R", "Repository"},
        Role.PRIMARY_PORT, new String[] {"PP", "PrimaryPort"},
        Role.SECONDARY_PORT, new String[] {"SP", "SecondaryPort"},
        Role.PORT, new String[] {"PT", "Port"});

    /** Roles whose interface and only implementation are merged into one box. */
    private static final Set<Role> MERGED = Set.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.PRIMARY_PORT);

    private static final String[] ENUM = {"V", "Enum"};

    private static final String[] COMMAND = {"DC", "DomainCommand"};

    private static final String[] QUERY = {"DC", "Query"};

    private static final Pattern PACKAGE_PREFIX = Pattern.compile("\\b(?:[a-z_][a-z0-9_]*\\.)+(?=[A-Z])");

    private static final Pattern JVM_OBJECT_ARRAY = Pattern.compile("\\[L([^;\\[\\]]+);");

    private static final Pattern JVM_PRIMITIVE_ARRAY = Pattern.compile("\\[([BCDFIJSZ])(?![\\w.])");

    private static final Map<String, String> PRIMITIVES = Map.of("B", "byte", "C", "char", "D", "double", "F",
        "float", "I", "int", "J", "long", "S", "short", "Z", "boolean");

    /**
     * Options of the domain picture.
     *
     * @param aggregatesLeft {@code true} to place the model frames on the left and the services right of them
     * @param fields         {@code true} to show fields and enum constants
     * @param methods        {@code true} to show the methods of the services and ports
     * @param layoutHint     comment above the invisible PlantUML edges of the layout with frames on the left
     */
    public record Options(boolean aggregatesLeft, boolean fields, boolean methods, String layoutHint) {
    }

    /**
     * Texts of the data links between types and aggregates, in the language of the diagrams.
     *
     * @param readsFrom     label of a read access, e.g. {@code <<reads from>>}
     * @param writesTo      label of a write access
     * @param projectedFrom label of a projection
     */
    public record EdgeTexts(String readsFrom, String writesTo, String projectedFrom) {
    }

    /**
     * Builds a domain diagram with aggregates: overview, aggregate, topic or part, with the content the flow rule
     * determined.
     *
     * @param model   the model
     * @param scope   types the diagram shows
     * @param options display options
     * @param texts   labels of the data links
     * @return the class diagram
     */
    public ClassDiagram domain(final ArchitectureModel model, final DiagramScope scope, final Options options,
            final EdgeTexts texts) {
        return new AggregateDiagramRun(model, scope, options, texts).build();
    }

    /**
     * Builds the domain picture.
     *
     * @param model   the model
     * @param options display options
     * @return the class diagram
     */
    public ClassDiagram picture(final ArchitectureModel model, final Options options) {
        return new Run(model, options, null).build();
    }

    /**
     * Builds the part of the domain picture that shows the given types, e.g. one frame with everything flowing into
     * it.
     *
     * @param model   the model
     * @param options display options
     * @param shown   types to show
     * @return the class diagram
     */
    public ClassDiagram picture(final ArchitectureModel model, final Options options, final Set<TypeRef> shown) {
        return new Run(model, options, Set.copyOf(shown)).build();
    }

    /**
     * Builds the overview of the areas of the domain picture: one box per area that has a diagram of its own, named
     * like it, grouped by the part of its root if the application declares parts, with a line where a type of one
     * area refers to another one.
     *
     * @param model   the model
     * @param options display options
     * @param roots   the roots of the areas with a diagram of their own
     * @return the class diagram
     */
    public ClassDiagram areas(final ArchitectureModel model, final Options options, final Set<TypeRef> roots) {
        final Run run = new Run(model, options, null);
        final ClassDiagram picture = run.build();
        final Map<String, String> titles = new LinkedHashMap<>();
        picture.items().stream().filter(Frame.class::isInstance).map(Frame.class::cast)
            .filter(frame -> roots.contains(TypeRef.of(frame.id().substring("frame:".length()))))
            .forEach(frame -> titles.put(frame.id(), frame.title()));
        final Map<String, List<Item>> byPart = new TreeMap<>();
        final boolean parts = model.partitioning().declared();
        titles.forEach((id, title) -> {
            final TypeRef root = TypeRef.of(id.substring("frame:".length()));
            final String part = parts ? model.partitioning().assignments().partitionOf(root).orElse("") : "";
            byPart.computeIfAbsent(part, key -> new ArrayList<>()).add(new Box(id, title, "VO", "Area", List.of(),
                null, root.qualifiedName()));
        });
        final List<Item> items = new ArrayList<>();
        byPart.forEach((part, boxes) -> {
            if (part.isEmpty()) {
                items.addAll(boxes);
            } else {
                items.add(new Frame("part:" + part, part, "AF", "Part", boxes));
            }
        });
        final Set<String> pairs = new LinkedHashSet<>();
        picture.items().stream().filter(Edge.class::isInstance).map(Edge.class::cast)
            .filter(edge -> titles.containsKey(edge.from()) && titles.containsKey(edge.to())
                && !edge.from().equals(edge.to()))
            .filter(edge -> pairs.add(edge.from() + "|" + edge.to()))
            .forEach(edge -> items.add(new Edge(edge.from(), edge.to(), Edge.Kind.DEPENDS, "")));
        return new ClassDiagram(ClassDiagram.Family.DOMAIN, Layout.DOWN, items);
    }

    /**
     * Returns the name of an area: the simple name of its root with the enclosing type, prefixed with the last
     * package segment if another root among the given ones has the same simple name.
     *
     * @param root  the root of the area
     * @param roots the roots of all areas
     * @return the name
     */
    public static String areaName(final TypeRef root, final Collection<TypeRef> roots) {
        final long same = roots.stream().filter(other -> other.simpleName().equals(root.simpleName())).count();
        final String packageName = root.packageName();
        return same > 1 ? packageName.substring(packageName.lastIndexOf('.') + 1) + "-" + root.simpleName()
            : root.simpleName();
    }

    /** One building of one picture. */
    private static final class Run {

        private final ArchitectureModel model;
        private final Options options;
        private final Set<TypeRef> shown;
        private final Map<TypeRef, TypeRef> mergedInto = new HashMap<>();
        private final Map<TypeRef, TypeRef> frameOf = new LinkedHashMap<>();
        private final Map<TypeRef, List<TypeRef>> frames = new TreeMap<>();

        Run(final ArchitectureModel model, final Options options, final Set<TypeRef> shown) {
            this.model = model;
            this.options = options;
            this.shown = shown;
        }

        private boolean isShown(final TypeRef type) {
            return shown == null || shown.contains(type);
        }

        /** Types with a role the picture considers: all, or the given ones. */
        private Stream<TypeRef> typesWithRoles() {
            return model.roles().keySet().stream().filter(type -> shown == null || shown.contains(type));
        }

        ClassDiagram build() {
            final List<TypeRef> services = typesWithRoles().filter(this::isService).toList();
            mergeImplementations(services);
            final List<TypeRef> commands = typesWithRoles()
                .filter(type -> model.rolesOf(type).has(Role.DOMAIN_COMMAND))
                .toList();
            buildFrames();
            final List<TypeRef> readModels = typesWithRoles().filter(this::isReadModel).toList();
            final Set<TypeRef> free = new LinkedHashSet<>(readModels);
            readModels.forEach(readModel -> model.types().get(readModel).fields().stream().map(FieldInfo::type)
                .filter(target -> isEnum(target) && !frameOf.containsKey(target)).sorted().forEach(free::add));

            final List<Item> items = new ArrayList<>();
            commands.forEach(command -> items.add(box(command, fieldLines(command))));
            services.stream().filter(service -> !mergedInto.containsKey(service))
                .forEach(service -> items.add(box(service, methodLines(service))));
            // Read models and the enums only they use stand outside the frames.
            free.forEach(type -> items.add(box(type, isEnum(type) ? enumLines(type) : fieldLines(type))));
            final Map<String, Edge> outerEdges = new LinkedHashMap<>();
            frames.forEach((root, members) -> {
                final List<Item> content = new ArrayList<>();
                members.forEach(member -> content.add(box(member,
                    isEnum(member) ? enumLines(member) : fieldLines(member))));
                for (final TypeRef member : members) {
                    if (isEnum(member)) {
                        continue;
                    }
                    for (final FieldInfo field : model.types().get(member).fields()) {
                        final TypeRef target = field.type();
                        if (target.equals(member)) {
                            continue;
                        }
                        if (isReadModel(target)) {
                            add(outerEdges, new Edge(frameId(root), id(target), Edge.Kind.DEPENDS, field.name()));
                        } else if (root.equals(frameOf.get(target))) {
                            content.add(new Edge(id(member), id(target), Edge.Kind.CONTAINS, field.name(),
                                field.cardinality()));
                        } else if (frameOf.containsKey(target)) {
                            add(outerEdges, new Edge(frameId(root), frameId(frameOf.get(target)), Edge.Kind.DEPENDS,
                                field.name() + member(target)));
                        }
                    }
                }
                items.add(new Frame(frameId(root), frameName(root), "AF", "Model", content));
            });
            for (final TypeRef readModel : readModels) {
                for (final FieldInfo field : model.types().get(readModel).fields()) {
                    final TypeRef target = field.type();
                    if (free.contains(target)) {
                        items.add(new Edge(id(readModel), id(target), Edge.Kind.CONTAINS, field.name(),
                            field.cardinality()));
                    } else if (frameOf.containsKey(target)) {
                        add(outerEdges, new Edge(id(readModel), frameId(frameOf.get(target)), Edge.Kind.DEPENDS,
                            field.name() + member(target)));
                    }
                }
            }
            items.addAll(outerEdges.values());
            items.addAll(serviceEdges(services, commands).values());
            return new ClassDiagram(ClassDiagram.Family.DOMAIN, options.aggregatesLeft()
                ? Layout.aggregatesLeft(options.layoutHint()) : Layout.DOWN, items);
        }

        // --- services ---------------------------------------------------------------------------------------

        /** Merges every service interface with its only implementation among the shown services. */
        private void mergeImplementations(final List<TypeRef> services) {
            for (final TypeRef type : services) {
                final TypeInfo info = model.types().get(type);
                final boolean mergeable = info.kind() == TypeKind.INTERFACE && model.rolesOf(type).dddRole()
                    .map(ResolvedRole::role).or(() -> model.rolesOf(type).hexagonalRole().map(ResolvedRole::role))
                    .filter(MERGED::contains).isPresent();
                if (!mergeable) {
                    continue;
                }
                final List<TypeRef> implementations = services.stream()
                    .filter(candidate -> model.types().get(candidate).kind() == TypeKind.CLASS)
                    .filter(candidate -> model.types().get(candidate).supertypes().contains(type))
                    .toList();
                if (implementations.size() == 1) {
                    mergedInto.put(implementations.get(0), type);
                }
            }
        }

        private Map<String, Edge> serviceEdges(final List<TypeRef> services, final List<TypeRef> commands) {
            final Map<String, Edge> edges = new LinkedHashMap<>();
            for (final TypeRef type : services) {
                final TypeRef box = box(type);
                final TypeInfo info = model.types().get(type);
                for (final TypeRef supertype : info.supertypes()) {
                    if (services.contains(supertype) && !box(supertype).equals(box)) {
                        add(edges, new Edge(id(box), id(box(supertype)), Edge.Kind.INHERITS, null));
                    }
                }
                for (final FieldInfo field : info.fields()) {
                    if (services.contains(field.type()) && !box(field.type()).equals(box)) {
                        add(edges, new Edge(id(box), id(box(field.type())), Edge.Kind.CALLS, null));
                    }
                }
                if (mergedInto.containsValue(type)) {
                    continue;
                }
                final Set<String> declared = declaredByShownSupertype(services, info);
                for (final MethodInfo method : info.methods()) {
                    if (!method.publicMethod() || declared.contains(method.name()) && !mergedInto.containsKey(type)) {
                        continue;
                    }
                    final String source = name(type) + "." + method.name();
                    for (final TypeRef parameter : method.parameterTypes()) {
                        if (commands.contains(parameter)) {
                            if (processes(type)) {
                                add(edges, new Edge(id(parameter), id(box), Edge.Kind.DEPENDS,
                                    "<<is processed by>> " + source));
                            }
                        } else if (isShownData(parameter)) {
                            add(edges, new Edge(id(box), target(parameter), Edge.Kind.DEPENDS,
                                "<<uses>>" + member(parameter)));
                        }
                    }
                    Stream.concat(frameOf.keySet().stream(), typesWithRoles().filter(this::isReadModel))
                        .filter(target -> containsType(method.declaredReturnType(), target))
                        .forEach(target -> add(edges, new Edge(id(box), target(target), Edge.Kind.DEPENDS,
                            "<<provides>> " + source + member(target))));
                }
            }
            return edges;
        }

        /**
         * Names of the methods declared by shown supertypes; a type that merely implements them does not repeat the
         * edges, unless it is merged with that supertype.
         */
        private Set<String> declaredByShownSupertype(final List<TypeRef> services, final TypeInfo info) {
            final Set<String> names = new HashSet<>();
            info.supertypes().stream().filter(services::contains).map(model.types()::get)
                .forEach(supertype -> supertype.methods().forEach(method -> names.add(method.name())));
            return names;
        }

        /**
         * Adds an edge unless an edge is written the same way; types of equal simple names and styles are written
         * the same way.
         */
        private void add(final Map<String, Edge> edges, final Edge edge) {
            edges.putIfAbsent(written(edge.from()) + " " + edge.kind() + " " + edge.text() + " " + written(edge.to()),
                edge);
        }

        private String written(final String id) {
            if (id.startsWith("frame:")) {
                return "AF " + frameName(TypeRef.of(id.substring("frame:".length())));
            }
            final TypeRef type = TypeRef.of(id);
            return style(type)[0] + " " + name(type) + " " + style(type)[1];
        }

        /**
         * Returns the title of a frame: the simple name of its root with the enclosing type, prefixed with the last
         * package segment if another frame has a root of the same name. The area diagrams are named the same way;
         * both renderers know a frame by its title, two frames of one title would be one.
         */
        private String frameName(final TypeRef root) {
            return areaName(root, frames.keySet());
        }

        private TypeRef box(final TypeRef type) {
            return mergedInto.getOrDefault(type, type);
        }

        private boolean processes(final TypeRef type) {
            final ResolvedRoles roles = model.rolesOf(box(type));
            return roles.has(Role.APPLICATION_SERVICE) || roles.has(Role.DOMAIN_SERVICE)
                || roles.has(Role.QUERY_HANDLER) || roles.has(Role.PRIMARY_PORT);
        }

        private List<String> methodLines(final TypeRef type) {
            if (!options.methods()) {
                return List.of();
            }
            return model.types().get(type).methods().stream().filter(MethodInfo::publicMethod)
                .sorted(Comparator.comparing(MethodInfo::name))
                .map(method -> "+ " + simplify(method.declaredReturnType()) + " " + method.name() + "("
                    + String.join(", ", method.parameterTypes().stream()
                        .map(parameter -> simplify(parameter.qualifiedName())).toList())
                    + ")")
                .toList();
        }

        // --- model frames ---------------------------------------------------------------------------------

        /** Assigns every model type and every enum it uses to the frame of a root. */
        private void buildFrames() {
            // The domain first, so that application models refer to its frames instead of holding its types.
            frameGroup(dataWith(DOMAIN));
            frameGroup(dataWith(Set.of(Role.APPLICATION_MODEL)));
            // Enums with a role of their own that no framed type reaches are roots as well.
            typesWithRoles().filter(this::isEnum)
                .filter(type -> model.rolesOf(type).dddRole()
                    .map(role -> DOMAIN.contains(role.role()) || role.role() == Role.APPLICATION_MODEL)
                    .orElse(false))
                .sorted(Comparator.comparing(DomainDiagramBuilder::name)).forEach(type -> assign(type, Set.of()));
        }

        /**
         * Builds the frames of one group of types: roots are the types that are no field of another type of the
         * group; types only reachable in cycles get frames of their own.
         */
        private void frameGroup(final Set<TypeRef> group) {
            final Set<TypeRef> contained = new HashSet<>();
            for (final TypeRef type : group) {
                model.types().get(type).fields().stream().map(FieldInfo::type)
                    .filter(target -> !target.equals(type) && group.contains(target))
                    .forEach(contained::add);
            }
            group.stream().filter(type -> !contained.contains(type))
                .sorted(Comparator.comparing(DomainDiagramBuilder::name))
                .forEach(root -> assign(root, group));
            group.stream().sorted(Comparator.comparing(DomainDiagramBuilder::name))
                .forEach(type -> assign(type, group));
        }

        private Set<TypeRef> dataWith(final Set<Role> roles) {
            return new TreeSet<>(typesWithRoles()
                .filter(type -> !isEnum(type) && model.rolesOf(type).dddRole()
                    .map(role -> roles.contains(role.role())).orElse(false))
                .toList());
        }

        private void assign(final TypeRef root, final Set<TypeRef> data) {
            if (frameOf.containsKey(root)) {
                return;
            }
            final List<TypeRef> members = new ArrayList<>();
            final Deque<TypeRef> open = new ArrayDeque<>();
            open.add(root);
            while (!open.isEmpty()) {
                final TypeRef type = open.poll();
                if (frameOf.containsKey(type)) {
                    continue;
                }
                frameOf.put(type, root);
                members.add(type);
                if (!isEnum(type)) {
                    model.types().get(type).fields().stream().map(FieldInfo::type)
                        .filter(target -> data.contains(target) || isEnum(target))
                        .forEach(open::add);
                }
            }
            frames.put(root, members);
        }

        private List<String> fieldLines(final TypeRef type) {
            if (!options.fields()) {
                return List.of();
            }
            return model.types().get(type).fields().stream()
                .map(field -> field.name() + ": " + simplify(field.declaredType())).toList();
        }

        private List<String> enumLines(final TypeRef type) {
            return options.fields() ? model.types().get(type).enumConstants() : List.of();
        }

        private String member(final TypeRef type) {
            return frameOf.containsKey(type) && !frameOf.get(type).equals(type) ? " " + name(type) : "";
        }

        // --- roles and styles -----------------------------------------------------------------------------

        private boolean isService(final TypeRef type) {
            final ResolvedRoles roles = model.rolesOf(type);
            return isShown(type) && (roles.dddRole().map(role -> SERVICES.containsKey(role.role())).orElse(false)
                || roles.dddRole().isEmpty()
                    && roles.hexagonalRole().map(role -> SERVICES.containsKey(role.role())).orElse(false));
        }

        private boolean isReadModel(final TypeRef type) {
            return isShown(type) && !isEnum(type) && model.rolesOf(type).dddRole()
                .map(role -> role.role() == Role.READ_MODEL).orElse(false);
        }

        /** Tells whether a type is drawn as model: in a frame or as a read model. */
        private boolean isShownData(final TypeRef type) {
            return frameOf.containsKey(type) || isReadModel(type);
        }

        /** Returns the end of an edge to a model type: the read model itself or the frame holding the type. */
        private String target(final TypeRef type) {
            return isReadModel(type) ? id(type) : frameId(frameOf.get(type));
        }

        private boolean isEnum(final TypeRef type) {
            final TypeInfo info = model.types().get(type);
            return info != null && info.kind() == TypeKind.ENUM && !model.scope().isIgnored(type);
        }

        private String[] style(final TypeRef type) {
            if (isEnum(type)) {
                return ENUM;
            }
            final ResolvedRoles roles = model.rolesOf(type);
            final Optional<ResolvedRole> ddd = roles.dddRole();
            if (ddd.isPresent() && ddd.get().role() == Role.DOMAIN_COMMAND) {
                return ddd.get().details().query() ? QUERY : COMMAND;
            }
            if (ddd.isPresent() && DATA.containsKey(ddd.get().role())) {
                return DATA.get(ddd.get().role());
            }
            if (ddd.isPresent() && SERVICES.containsKey(ddd.get().role())) {
                return SERVICES.get(ddd.get().role());
            }
            return roles.hexagonalRole().map(role -> SERVICES.get(role.role())).orElse(SERVICES.get(Role.PORT));
        }

        private Box box(final TypeRef type, final List<String> members) {
            final String[] style = style(type);
            return new Box(id(type), name(type), style[0], style[1], List.of(members), null, type.qualifiedName());
        }
    }

    private static String id(final TypeRef type) {
        return type.qualifiedName();
    }

    private static String frameId(final TypeRef root) {
        return "frame:" + root.qualifiedName();
    }

    private static boolean containsType(final String declared, final TypeRef type) {
        return Pattern.compile("\\b" + Pattern.quote(type.qualifiedName()) + "\\b").matcher(declared).find();
    }

    private static String name(final TypeRef type) {
        final String qualified = type.qualifiedName();
        return qualified.substring(Math.max(qualified.lastIndexOf('.'), qualified.lastIndexOf('$')) + 1);
    }

    /**
     * Shortens a type name to simple names and writes arrays as {@code Type...}; nomnoml reads brackets as syntax.
     *
     * @param typeName type name, possibly with type arguments or in JVM notation
     * @return the shortened name
     */
    static String simplify(final String typeName) {
        String text = typeName.replace('$', '.');
        text = JVM_OBJECT_ARRAY.matcher(text).replaceAll("$1[]");
        final Matcher primitive = JVM_PRIMITIVE_ARRAY.matcher(text);
        final StringBuilder result = new StringBuilder();
        while (primitive.find()) {
            primitive.appendReplacement(result, PRIMITIVES.get(primitive.group(1)) + "[]");
        }
        primitive.appendTail(result);
        return PACKAGE_PREFIX.matcher(result.toString()).replaceAll("").replace("[]", "...").replace('[', '(')
            .replace(']', ')');
    }
}
