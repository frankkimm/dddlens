package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelSequenceDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Renders the sequence diagrams of applications without aggregates from the role model: the calls come from the
 * bytecode of the methods (in order of their first appearance, calls inside lambdas included), no weaving and no
 * DomainLifeCycles are needed.
 *
 * <p>Starts are the application services with a public method taking a command that is no query, the writing use
 * cases (see {@link SequenceEntries}) and the services named in {@code diagrams.sequenceEntryPoints}; with
 * {@code diagrams.allUseCases} also the reading ones and the query handlers. Calls to services go to their only
 * implementation; calls to an outbound port go to the adapter implementing it and on to its persistence steps. Data types, getters and types
 * without role do not appear (a type counts as port by its package only if it is an interface); calls of own methods that call nothing outside are collected in a note.
 */
public class ModelSequenceDiagramAdapter implements ModelSequenceDiagramPort {

    private static final int MAX_DEPTH = 8;

    private static final Pattern GETTER = Pattern.compile("(get|is)[A-Z].*");

    private static final Set<Role> PARTICIPANTS = Set.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE, Role.REPOSITORY, Role.PRIMARY_PORT, Role.SECONDARY_PORT,
        Role.PORT);

    private static final Set<Role> PORTS = Set.of(Role.OUTBOUND_SERVICE, Role.REPOSITORY, Role.SECONDARY_PORT,
        Role.PORT);

    private final AdapterCodePort adapterCodePort;

    /**
     * Creates the adapter.
     *
     * @param adapterCodePort access to the code of the outbound adapters
     */
    public ModelSequenceDiagramAdapter(final AdapterCodePort adapterCodePort) {
        this.adapterCodePort = Objects.requireNonNull(adapterCodePort, "adapterCodePort");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Diagram> render(final ArchitectureModel model, final RenderingEnvironment environment) {
        try (AdapterCode adapters = adapterCodePort.open(environment)) {
            return new Builder(model, environment.configuration(), adapters, environment.useCaseKinds().reading())
                .build();
        }
    }

    /**
     * Builds the diagrams of one rendering run.
     */
    private static final class Builder {

        private final ArchitectureModel model;
        private final DddlensConfiguration configuration;
        private final AdapterCode adapters;
        private final Labels labels;
        private final PackagePattern portPackage;
        private final Set<String> expandedAdapterMethods = new HashSet<>();
        /** The use case each implementation is the entry of, from the configured or found entry points. */
        private final Map<TypeRef, TypeRef> portOf = new HashMap<>();
        /** Per use case whether it reads, as decided from what it reaches. */
        private final Map<TypeRef, Boolean> decided;

        Builder(final ArchitectureModel model, final DddlensConfiguration configuration, final AdapterCode adapters,
                final Map<TypeRef, Boolean> decided) {
            this.model = model;
            this.decided = decided;
            this.configuration = configuration;
            this.adapters = adapters;
            this.labels = Labels.of(configuration.output().language());
            final var adaptersConfig = configuration.adapters();
            this.portPackage = adaptersConfig == null || adaptersConfig.portPackage() == null ? null
                : PackagePattern.relativeTo(configuration.basePackage(), adaptersConfig.portPackage());
        }

        List<Diagram> build() {
            final Map<TypeRef, List<MethodInfo>> entries = new LinkedHashMap<>();
            final boolean all = configuration.diagrams().allUseCases();
            final SequenceEntries useCases = new SequenceEntries(model, decided);
            final List<TypeRef> commands = model.typesWithRole(Role.DOMAIN_COMMAND).stream()
                .filter(command -> all || !useCases.isQuery(command))
                .toList();
            final List<TypeRef> services = new ArrayList<>(model.typesWithRole(Role.APPLICATION_SERVICE));
            if (all) {
                services.addAll(model.typesWithRole(Role.QUERY_HANDLER));
            }
            for (final TypeRef command : commands) {
                for (final TypeRef service : services) {
                    final TypeInfo info = model.types().get(service);
                    if (info.kind() != TypeKind.CLASS) {
                        continue;
                    }
                    info.methods().stream()
                        .filter(method -> method.publicMethod() && method.parameterTypes().equals(List.of(command)))
                        .findFirst()
                        .ifPresent(method -> add(entries, service, method));
                }
            }
            // Use cases are the inbound ports, whatever their methods take.
            useCases.useCases(all).forEach(port -> addEntryPoint(entries, port));
            for (final String name : configuration.diagrams().sequenceEntryPoints()) {
                addEntryPoint(entries, configuration.resolveType(name, model.types().keySet()));
            }
            final DiagramNaming naming = DiagramNaming.of(configuration.output());
            final List<Diagram> diagrams = new ArrayList<>();
            entries.forEach((service, starts) -> {
                final String name = name(service).replaceFirst("(Handler|Service)$", "");
                final String title = labels.get("diagram.sequence", name);
                final Sequence sequence = diagram(service, starts);
                // the use case first, so that pages and the model export find the sequence of a use case
                final List<TypeRef> focus = new ArrayList<>();
                Optional.ofNullable(portOf.get(service)).ifPresent(focus::add);
                if (!focus.contains(service)) {
                    focus.add(service);
                }
                diagrams.add(Diagram.of(new DiagramSpec(naming.id(DiagramKind.SEQUENCE, name), DiagramKind.SEQUENCE,
                    title, focus), sequence));
            });
            return diagrams;
        }

        /**
         * Adds the public methods of the implementations of a service that the service declares.
         */
        private void addEntryPoint(final Map<TypeRef, List<MethodInfo>> entries, final TypeRef service) {
            final TypeInfo declared = model.types().get(service);
            if (declared == null) {
                return;
            }
            final Set<String> names = declared.methods().stream().filter(MethodInfo::publicMethod)
                .map(MethodInfo::name).collect(Collectors.toSet());
            for (final TypeRef implementation : implementations(service)) {
                model.types().get(implementation).methods().stream()
                    .filter(method -> method.publicMethod() && names.contains(method.name()))
                    .forEach(method -> add(entries, implementation, method));
                portOf.putIfAbsent(implementation, service);
            }
        }

        /** Adds a start of a sequence once. */
        private static void add(final Map<TypeRef, List<MethodInfo>> entries, final TypeRef service,
                final MethodInfo method) {
            final List<MethodInfo> starts = entries.computeIfAbsent(service, key -> new ArrayList<>());
            if (!starts.contains(method)) {
                starts.add(method);
            }
        }

        private Sequence diagram(final TypeRef service, final List<MethodInfo> starts) {
            expandedAdapterMethods.clear();
            final Sequence diagram = new Sequence();
            final String alias = participant(diagram, service);
            for (final MethodInfo start : starts) {
                diagram.start(alias, label(start));
                final Deque<String> stack = new ArrayDeque<>();
                stack.push(key(service, start));
                render(diagram, alias, service, start, stack);
                diagram.deactivate(alias);
            }
            return diagram;
        }

        /**
         * Draws the calls of a method. Calls of own methods that call nothing outside are collected in a note.
         */
        private void render(final Sequence diagram, final String callerAlias, final TypeRef owner,
                final MethodInfo method, final Deque<String> stack) {
            final List<String> internal = new ArrayList<>();
            for (final CallSite call : method.calls()) {
                if (call.owner().equals(owner)) {
                    final Optional<MethodInfo> own = method(owner, call);
                    if (own.isEmpty()) {
                        continue;
                    }
                    if (!callsOutside(owner, own.get(), new ArrayDeque<>(stack))) {
                        if (!internal.contains(call.method())) {
                            internal.add(call.method());
                        }
                    } else if (stack.size() < MAX_DEPTH && !stack.contains(key(owner, own.get()))) {
                        // Own helper that calls outside: its calls appear inline.
                        stack.push(key(owner, own.get()));
                        render(diagram, callerAlias, owner, own.get(), stack);
                        stack.pop();
                    }
                    continue;
                }
                if (!participates(call.owner()) || GETTER.matcher(call.method()).matches()) {
                    continue;
                }
                flush(diagram, callerAlias, internal);
                if (isPort(call.owner())) {
                    callPort(diagram, callerAlias, call);
                    continue;
                }
                final TypeRef target = target(call.owner());
                final Optional<MethodInfo> called = method(target, call)
                    .or(() -> method(call.owner(), call));
                if (called.isEmpty() || !called.get().publicMethod()) {
                    continue;
                }
                final String alias = participant(diagram, target);
                if (!diagram.call(callerAlias, alias, label(called.get()))) {
                    continue;
                }
                final String key = key(target, called.get());
                if (stack.size() < MAX_DEPTH && !stack.contains(key)) {
                    diagram.activate(alias);
                    stack.push(key);
                    render(diagram, alias, target, called.get(), stack);
                    stack.pop();
                    diagram.deactivate(alias);
                }
            }
            flush(diagram, callerAlias, internal);
        }

        private boolean callsOutside(final TypeRef owner, final MethodInfo method, final Deque<String> stack) {
            if (stack.size() >= MAX_DEPTH || stack.contains(key(owner, method))) {
                return false;
            }
            stack.push(key(owner, method));
            try {
                for (final CallSite call : method.calls()) {
                    if (!call.owner().equals(owner)) {
                        if (participates(call.owner())) {
                            return true;
                        }
                    } else {
                        final Optional<MethodInfo> own = method(owner, call);
                        if (own.isPresent() && callsOutside(owner, own.get(), stack)) {
                            return true;
                        }
                    }
                }
                return false;
            } finally {
                stack.pop();
            }
        }

        private void callPort(final Sequence diagram, final String callerAlias, final CallSite call) {
            final MethodInfo called = method(call.owner(), call).orElse(null);
            final String label = called == null ? call.method() + "()" : label(called);
            List<TypeRef> implementing = adapters.adapters(call.owner());
            if (implementing.isEmpty()) {
                // Without adapters.out in the configuration the adapters come from the analysed types.
                implementing = implementations(call.owner()).stream().filter(type -> !type.equals(call.owner()))
                    .toList();
            }
            if (implementing.size() != 1) {
                final String alias = participant(diagram, call.owner());
                diagram.call(callerAlias, alias, label);
                if (implementing.size() > 1) {
                    diagram.note(alias, labels.get("sequence.implementedBy") + " " + implementing.stream()
                        .map(Builder::name).collect(Collectors.joining(", ")));
                }
                return;
            }
            final TypeRef adapter = implementing.get(0);
            final String alias = diagram.participant(adapter.qualifiedName(), name(adapter), "Adapter");
            if (!diagram.call(callerAlias, alias, label + " [" + name(call.owner()) + "]")) {
                return;
            }
            if (!expandedAdapterMethods.add(adapter.qualifiedName() + "#" + call.method())) {
                return;
            }
            diagram.activate(alias);
            final int parameters = called == null ? 0 : called.parameterTypes().size();
            // Each step of the adapter method once, in order of its first appearance.
            final Set<String> shown = new HashSet<>();
            for (final AdapterCode.Step step : adapters.steps(adapter, call.method(), parameters)) {
                if (shown.add(step.participant() + "#" + step.method())) {
                    final String target = diagram.participant(step.participant(), step.name(), step.stereotype());
                    diagram.call(alias, target, step.method() + "()");
                }
            }
            diagram.deactivate(alias);
        }

        private void flush(final Sequence diagram, final String alias, final List<String> internal) {
            if (!internal.isEmpty()) {
                diagram.note(alias, labels.get("sequence.internal") + ": " + String.join(",\\n", internal));
                internal.clear();
            }
        }

        private boolean participates(final TypeRef type) {
            final ResolvedRoles roles = model.rolesOf(type);
            return roles.dddRole().map(role -> PARTICIPANTS.contains(role.role())).orElse(false)
                || roles.hexagonalRole().map(role -> PARTICIPANTS.contains(role.role())).orElse(false)
                || portPackage != null && isInterface(type) && portPackage.matches(type.packageName());
        }

        private boolean isInterface(final TypeRef type) {
            final TypeInfo info = model.types().get(type);
            return info != null && info.kind() == TypeKind.INTERFACE;
        }

        private boolean isPort(final TypeRef type) {
            if (portPackage != null && isInterface(type) && portPackage.matches(type.packageName())) {
                return true;
            }
            final ResolvedRoles roles = model.rolesOf(type);
            final boolean port = roles.dddRole().map(role -> PORTS.contains(role.role())).orElse(false)
                || roles.hexagonalRole().map(role -> PORTS.contains(role.role())).orElse(false);
            return port;
        }

        /**
         * Returns the only concrete implementation of a type among the analysed types, or the type itself.
         */
        private TypeRef target(final TypeRef type) {
            final List<TypeRef> implementations = implementations(type);
            return implementations.size() == 1 ? implementations.get(0) : type;
        }

        private List<TypeRef> implementations(final TypeRef type) {
            final TypeInfo info = model.types().get(type);
            if (info != null && info.kind() == TypeKind.CLASS) {
                return List.of(type);
            }
            return model.types().values().stream()
                .filter(candidate -> candidate.kind() == TypeKind.CLASS && candidate.supertypes().contains(type))
                .map(TypeInfo::type)
                .toList();
        }

        /**
         * The method a call reaches in a type: with overloads the one with the parameter types of the call, when they
         * are known (from classes); otherwise the first of that name.
         */
        private Optional<MethodInfo> method(final TypeRef type, final CallSite call) {
            final TypeInfo info = model.types().get(type);
            if (info == null) {
                return Optional.empty();
            }
            return info.methods().stream().filter(call::calls).findFirst()
                .or(() -> info.methods().stream().filter(method -> method.name().equals(call.method())).findFirst());
        }

        private String participant(final Sequence diagram, final TypeRef type) {
            final ResolvedRoles roles = model.rolesOf(type);
            final String stereotype = roles.dddRole().map(role -> switch (role.role()) {
                case DOMAIN_SERVICE -> "DomainService";
                case REPOSITORY -> "Repository";
                case OUTBOUND_SERVICE -> "OutboundService";
                case QUERY_HANDLER -> "QueryHandler";
                default -> "ApplicationService";
            }).orElseGet(() -> roles.hexagonalRole().map(role -> switch (role.role()) {
                case SECONDARY_PORT, PORT -> "OutboundService";
                default -> "ApplicationService";
            }).orElse("ApplicationService"));
            return diagram.participant(type.qualifiedName(), name(type), stereotype);
        }

        private static String label(final MethodInfo method) {
            return method.name() + method.parameterTypes().stream().map(Builder::name)
                .collect(Collectors.joining(", ", "(", ")"));
        }

        private static String key(final TypeRef type, final MethodInfo method) {
            return type.qualifiedName() + "#" + method.name() + method.parameterTypes();
        }

        private static String name(final TypeRef type) {
            final String qualified = type.qualifiedName();
            return qualified.substring(Math.max(qualified.lastIndexOf('.'), qualified.lastIndexOf('$')) + 1);
        }
    }
}
