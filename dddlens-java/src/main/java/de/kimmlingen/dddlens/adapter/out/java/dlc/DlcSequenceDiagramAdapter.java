package de.kimmlingen.dddlens.adapter.out.java.dlc;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.WovenSequenceDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import io.domainlifecycles.mirror.api.DomainCommandMirror;
import io.domainlifecycles.mirror.api.DomainMirror;
import io.domainlifecycles.mirror.api.DomainType;
import io.domainlifecycles.mirror.api.DomainTypeMirror;
import io.domainlifecycles.mirror.api.MethodMirror;
import io.domainlifecycles.plugins.staticanalysis.DomainCallsAnalyzerImpl;
import io.domainlifecycles.plugins.util.DLCUtils;
import io.domainlifecycles.staticanalysis.DomainCalls;
import io.domainlifecycles.staticanalysis.DomainMethod;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Renders one sequence diagram per writing use case from the static call analysis of DomainLifeCycles.
 *
 * <p>Starts are the application services processing a command that is no query, the writing use cases (see
 * {@link SequenceEntries}) and the services named in {@code diagrams.sequenceEntryPoints}; with
 * {@code diagrams.allUseCases} also the reading ones. The calls between the building blocks come from the call
 * analysis and appear in the order of their source lines; branches and loops are not shown. Calls to an outbound port go to the adapter
 * implementing it and further to its repositories or the {@code EntityManager}. Getters, value objects, identities
 * and enums do not appear.
 */
public class DlcSequenceDiagramAdapter implements WovenSequenceDiagramPort {

    private static final int MAX_DEPTH = 8;

    private static final Set<DomainType> HIDDEN = EnumSet.of(DomainType.VALUE_OBJECT, DomainType.IDENTITY,
        DomainType.ENUM, DomainType.DOMAIN_COMMAND, DomainType.DOMAIN_EVENT, DomainType.READ_MODEL,
        DomainType.NON_DOMAIN);

    private static final Set<String> OBJECT_METHODS = Set.of("equals", "hashCode", "toString");

    private final AdapterCodePort adapterCodePort;

    /**
     * Creates the adapter.
     *
     * @param adapterCodePort access to the code of the outbound adapters
     */
    public DlcSequenceDiagramAdapter(final AdapterCodePort adapterCodePort) {
        this.adapterCodePort = Objects.requireNonNull(adapterCodePort, "adapterCodePort");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Diagram> render(final ArchitectureModel model, final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        final List<URL> classpath = classpath(environment);
        final String[] packages = domainPackages(configuration);
        final DomainMirror mirror = DLCUtils.initializeDomainMirrorFromClassPath(classpath, packages);
        // The calls are looked for in the own classes only; the libraries do not call back into them.
        final DomainCalls calls = new DomainCallsAnalyzerImpl().analyze(ownClasses(environment), mirror,
            List.of(packages));
        try (AdapterCode adapters = adapterCodePort.open(environment)) {
            return new Builder(model, configuration, mirror, calls, adapters, environment.useCaseKinds().reading())
                .build();
        }
    }

    /**
     * Builds the diagrams of one rendering run.
     */
    private static final class Builder {

        private final ArchitectureModel model;
        private final DddlensConfiguration configuration;
        private final DomainMirror mirror;
        private final DomainCalls calls;
        private final AdapterCode adapters;
        private final PackagePattern portPackage;
        private final Labels labels;
        private final Map<String, DomainMethod> methods = new HashMap<>();
        private final Set<String> expandedAdapterMethods = new HashSet<>();
        /** The use case each implementation is the entry of, from the configured or found entry points. */
        private final Map<String, String> portOf = new HashMap<>();
        /** Per use case whether it reads, as decided from what it reaches. */
        private final Map<TypeRef, Boolean> decided;

        Builder(final ArchitectureModel model, final DddlensConfiguration configuration, final DomainMirror mirror,
                final DomainCalls calls, final AdapterCode adapters, final Map<TypeRef, Boolean> decided) {
            this.model = model;
            this.decided = decided;
            this.configuration = configuration;
            this.mirror = mirror;
            this.calls = calls;
            this.adapters = adapters;
            final var adaptersConfig = configuration.adapters();
            this.portPackage = adaptersConfig == null || adaptersConfig.portPackage() == null ? null
                : PackagePattern.relativeTo(configuration.basePackage(), adaptersConfig.portPackage());
            this.labels = Labels.of(configuration.output().language());
            // Callers first: only their instance knows the calls of a method. A method seen first as called would
            // otherwise hide its own calls, depending on the order of the analysis.
            for (final DomainMethod caller : calls.callers()) {
                methods.put(key(caller), caller);
            }
            for (final DomainMethod caller : calls.callers()) {
                calls.callsFor(caller).methods().forEach(called -> methods.putIfAbsent(key(called), called));
            }
        }

        List<Diagram> build() {
            final Map<String, List<DomainMethod>> entries = new LinkedHashMap<>();
            final boolean all = configuration.diagrams().allUseCases();
            for (final DomainCommandMirror command : mirror.getAllDomainCommandMirrors().stream()
                .filter(this::writing)
                .sorted(Comparator.comparing(DomainCommandMirror::getTypeName)).toList()) {
                for (final DomainTypeMirror service : command.getProcessingApplicationServices()) {
                    if (!service.isAbstract() && (all || !model.rolesOf(TypeRef.of(service.getTypeName()))
                        .has(Role.QUERY_HANDLER))) {
                        entry(service, command.getTypeName())
                            .ifPresent(method -> add(entries, service.getTypeName(), method));
                    }
                }
            }
            // Use cases are the inbound ports, whatever their methods take.
            new SequenceEntries(model, decided).useCases(all)
                .forEach(port -> addEntryPoint(entries, port.qualifiedName()));
            final Set<TypeRef> known = model.types().keySet();
            for (final String name : configuration.diagrams().sequenceEntryPoints()) {
                addEntryPoint(entries, configuration.resolveType(name, known).qualifiedName());
            }
            final DiagramNaming naming = DiagramNaming.of(configuration.output());
            final List<Diagram> diagrams = new ArrayList<>();
            // the reflection gives the methods in no fixed order; the starts follow the order of the source
            entries.replaceAll((service, starts) -> starts.stream().sorted(Comparator.comparingInt(
                (DomainMethod start) -> sourceIndex(service, start)).thenComparing(DlcSequenceDiagramAdapter::signature)).toList());
            entries.forEach((service, starts) -> {
                final String name = simpleName(service).replaceFirst("(Handler|Service)$", "");
                final String title = labels.get("diagram.sequence", name);
                final Sequence sequence = diagram(service, starts);
                // the use case first, so that pages and the model export find the sequence of a use case
                final List<TypeRef> focus = new ArrayList<>();
                Optional.ofNullable(portOf.get(service)).map(TypeRef::of).ifPresent(focus::add);
                if (!focus.contains(TypeRef.of(service))) {
                    focus.add(TypeRef.of(service));
                }
                diagrams.add(Diagram.of(new DiagramSpec(naming.id(DiagramKind.SEQUENCE, name), DiagramKind.SEQUENCE,
                    title, focus), sequence));
            });
            return diagrams;
        }

        /**
         * Checks whether a command gets sequence diagrams: it has no role marking it as query, or queries are
         * switched on with {@code diagrams.allUseCases}.
         */
        private boolean writing(final DomainCommandMirror command) {
            return configuration.diagrams().allUseCases() || model.rolesOf(TypeRef.of(command.getTypeName()))
                .dddRole().map(role -> !role.details().query()).orElse(true);
        }

        /**
         * Adds the methods of the implementations of a service that the service declares.
         */
        private void addEntryPoint(final Map<String, List<DomainMethod>> entries, final String serviceName) {
            final Set<String> entryMethods = entryMethodNames(serviceName);
            for (final DomainTypeMirror implementation : implementations(serviceName)) {
                implementation.getMethods().stream()
                    .filter(method -> entryMethods.contains(method.getName()) && !method.isOverridden())
                    .map(method -> domainMethod(implementation.getTypeName(), method))
                    .forEach(method -> add(entries, implementation.getTypeName(), method));
                portOf.putIfAbsent(implementation.getTypeName(), serviceName);
            }
        }

        /**
         * Returns the position of a method among the methods of its type in the model, which keeps the order of the
         * source; methods the model does not know come last.
         */
        private int sourceIndex(final String service, final DomainMethod method) {
            final var type = model.types().get(TypeRef.of(service));
            if (type == null) {
                return Integer.MAX_VALUE;
            }
            final int parameters = method.mirror().getParameters() == null ? -1
                : method.mirror().getParameters().size();
            for (int index = 0; index < type.methods().size(); index++) {
                final var candidate = type.methods().get(index);
                if (candidate.name().equals(method.name())
                    && (parameters < 0 || candidate.parameterTypes().size() == parameters)) {
                    return index;
                }
            }
            return Integer.MAX_VALUE;
        }

        /** Adds a start of a sequence once. */
        private static void add(final Map<String, List<DomainMethod>> entries, final String service,
                final DomainMethod method) {
            final List<DomainMethod> starts = entries.computeIfAbsent(service, key -> new ArrayList<>());
            if (starts.stream().noneMatch(start -> key(start).equals(key(method)))) {
                starts.add(method);
            }
        }

        /**
         * Returns the names of the public methods declared by a configured entry point type.
         */
        private Set<String> entryMethodNames(final String serviceName) {
            final var type = model.types().get(TypeRef.of(serviceName));
            if (type == null) {
                return Set.of();
            }
            return type.methods().stream().map(method -> method.name()).collect(Collectors.toSet());
        }

        private Sequence diagram(final String service, final List<DomainMethod> starts) {
            expandedAdapterMethods.clear();
            final Sequence diagram = new Sequence();
            final String alias = participant(diagram, service);
            for (final DomainMethod start : starts) {
                diagram.start(alias, label(start));
                final Deque<String> stack = new ArrayDeque<>();
                stack.push(key(start));
                render(diagram, alias, start, stack);
                diagram.deactivate(alias);
            }
            return diagram;
        }

        /**
         * Draws the calls of a method. Self calls that call nothing outside the own participant (private checks and
         * helpers) are collected in a note at the participant.
         */
        private void render(final Sequence diagram, final String callerAlias, final DomainMethod method,
                final Deque<String> stack) {
            final List<String> internal = new ArrayList<>();
            for (final DomainCalls.CallSite site : sortedSites(method)) {
                final DomainMethod called = site.called();
                if (hidden(called)) {
                    continue;
                }
                final String typeName = called.typeName();
                if (isPort(typeName)) {
                    flushInternal(diagram, callerAlias, internal);
                    callPort(diagram, callerAlias, called);
                    continue;
                }
                final String target = target(typeName);
                final DomainMethod next = methods.getOrDefault(target + "#" + signature(called), called);
                if (target.equals(method.typeName()) && !callsOutside(next, target, new ArrayDeque<>(stack))) {
                    if (!internal.contains(called.name())) {
                        internal.add(called.name());
                    }
                    continue;
                }
                flushInternal(diagram, callerAlias, internal);
                final String alias = participant(diagram, target);
                if (!diagram.call(callerAlias, alias, label(called))) {
                    continue;
                }
                if (stack.size() < MAX_DEPTH && !stack.contains(key(next))) {
                    diagram.activate(alias);
                    stack.push(key(next));
                    render(diagram, alias, next, stack);
                    stack.pop();
                    diagram.deactivate(alias);
                }
            }
            flushInternal(diagram, callerAlias, internal);
        }

        private boolean isPort(final String typeName) {
            return portPackage != null && portPackage.matches(packageName(typeName));
        }

        private List<DomainCalls.CallSite> sortedSites(final DomainMethod method) {
            final List<DomainCalls.CallSite> sites = new ArrayList<>(calls.callsFor(method).callSites());
            sites.sort(Comparator.comparingInt(site -> site.lineNumber() < 0 ? Integer.MAX_VALUE : site.lineNumber()));
            return sites;
        }

        private String target(final String typeName) {
            final List<DomainTypeMirror> implementations = implementations(typeName);
            return implementations.size() == 1 ? implementations.get(0).getTypeName() : typeName;
        }

        /**
         * Checks whether a method calls another participant or a port, directly or via own helper methods.
         */
        private boolean callsOutside(final DomainMethod method, final String owner, final Deque<String> stack) {
            if (stack.size() >= MAX_DEPTH || stack.contains(key(method))) {
                return false;
            }
            stack.push(key(method));
            try {
                for (final DomainCalls.CallSite site : sortedSites(method)) {
                    final DomainMethod called = site.called();
                    if (hidden(called)) {
                        continue;
                    }
                    if (isPort(called.typeName())) {
                        return true;
                    }
                    final String target = target(called.typeName());
                    if (!target.equals(owner) || callsOutside(
                        methods.getOrDefault(target + "#" + signature(called), called), owner, stack)) {
                        return true;
                    }
                }
                return false;
            } finally {
                stack.pop();
            }
        }

        private void flushInternal(final Sequence diagram, final String alias, final List<String> internal) {
            if (!internal.isEmpty()) {
                diagram.note(alias, labels.get("sequence.internal") + ": " + String.join(",\\n", internal));
                internal.clear();
            }
        }

        private void callPort(final Sequence diagram, final String callerAlias, final DomainMethod called) {
            final List<TypeRef> implementing = adapters.adapters(TypeRef.of(called.typeName()));
            if (implementing.size() != 1) {
                final String alias = participant(diagram, called.typeName());
                diagram.call(callerAlias, alias, label(called));
                if (implementing.size() > 1) {
                    diagram.note(alias, labels.get("sequence.implementedBy") + " " + implementing.stream()
                        .map(type -> simpleName(type.qualifiedName())).collect(Collectors.joining(", ")));
                }
                return;
            }
            final TypeRef adapter = implementing.get(0);
            final String alias = diagram.participant(adapter.qualifiedName(), simpleName(adapter.qualifiedName()),
                "Adapter");
            if (!diagram.call(callerAlias, alias, label(called) + " [" + simpleName(called.typeName()) + "]")) {
                return;
            }
            // Show the content of an adapter method only on its first call in the diagram.
            if (!expandedAdapterMethods.add(adapter.qualifiedName() + "#" + signature(called))) {
                return;
            }
            diagram.activate(alias);
            for (final AdapterCode.Step step : adapters.steps(adapter, called.name(),
                called.mirror().getParameters().size())) {
                final String target = diagram.participant(step.participant(), step.name(), step.stereotype());
                diagram.call(alias, target, step.method() + "()");
            }
            diagram.deactivate(alias);
        }

        private boolean hidden(final DomainMethod called) {
            if (OBJECT_METHODS.contains(called.name()) || called.mirror().isGetter()) {
                return true;
            }
            return mirror.getDomainTypeMirror(called.typeName())
                .map(type -> HIDDEN.contains(((DomainTypeMirror) type).getDomainType()))
                .orElse(true);
        }

        private List<DomainTypeMirror> implementations(final String typeName) {
            final Optional<DomainTypeMirror> type = mirror.getDomainTypeMirror(typeName);
            if (type.isPresent() && !type.get().isAbstract()) {
                return List.of(type.get());
            }
            return mirror.getAllDomainTypeMirrors().stream()
                .filter(candidate -> !candidate.isAbstract()
                    && (candidate.getAllInterfaceTypeNames().contains(typeName)
                        || candidate.getInheritanceHierarchyTypeNames().contains(typeName)))
                .toList();
        }

        private Optional<DomainMethod> entry(final DomainTypeMirror service, final String commandType) {
            return service.getMethods().stream()
                .filter(method -> method.getParameters().size() == 1
                    && commandType.equals(method.getParameters().get(0).getType().getTypeName()))
                .findFirst()
                .map(method -> domainMethod(service.getTypeName(), method));
        }

        private DomainMethod domainMethod(final String typeName, final MethodMirror method) {
            final DomainMethod candidate = new DomainMethod(typeName, method);
            return methods.getOrDefault(key(candidate), candidate);
        }

        private String participant(final Sequence diagram, final String typeName) {
            final String stereotype = mirror.getDomainTypeMirror(typeName)
                .map(type -> stereotype(((DomainTypeMirror) type).getDomainType()))
                .orElse("ApplicationService");
            return diagram.participant(typeName, simpleName(typeName), stereotype);
        }

        private static String stereotype(final DomainType type) {
            return switch (type) {
                case AGGREGATE_ROOT -> "AggregateRoot";
                case ENTITY -> "Entity";
                case DOMAIN_SERVICE -> "DomainService";
                case REPOSITORY -> "Repository";
                case OUTBOUND_SERVICE -> "OutboundService";
                case QUERY_HANDLER -> "QueryHandler";
                default -> "ApplicationService";
            };
        }

        private static String label(final DomainMethod method) {
            return method.name() + method.mirror().getParameters().stream()
                .map(parameter -> parameter.getType().getTypeName())
                .map(Builder::simpleName)
                .collect(Collectors.joining(", ", "(", ")"));
        }

        private static String key(final DomainMethod method) {
            return method.typeName() + "#" + signature(method);
        }

        private static String simpleName(final String typeName) {
            final String withoutGenerics = typeName.replaceAll("<.*", "");
            return withoutGenerics.substring(Math.max(withoutGenerics.lastIndexOf('.'),
                withoutGenerics.lastIndexOf('$')) + 1);
        }

        private static String packageName(final String typeName) {
            final int dot = typeName.lastIndexOf('.');
            return dot < 0 ? "" : typeName.substring(0, dot);
        }
    }

    /**
     * Returns the signature of a method with the containers of its parameters. The analysis names a parameter by the
     * type it holds, so that {@code enrich(List<Unit>)} and {@code enrich(Optional<Unit>)} would have the same
     * signature and one would hide the other, depending on the order of the analysis.
     *
     * @param method the method
     * @return name and parameter types with their containers, e.g. {@code enrich(java.util.List<com.example.Unit>)}
     */
    static String signature(final DomainMethod method) {
        if (method.mirror().getParameters() == null) {
            return method.signature();
        }
        return method.name() + "(" + String.join(",", method.mirror().getParameters().stream()
            .map(parameter -> parameter.getType().getContainerTypeName()
                .map(container -> container + "<" + parameter.getType().getTypeName() + ">")
                .orElse(parameter.getType().getTypeName()))
            .toList()) + ")";
    }

    /**
     * Returns the class path of the DomainLifeCycles analysis: woven copies first, then the analysed entries and
     * their dependencies; entries that do not exist are left out.
     *
     * @param environment rendering environment
     * @return the class path
     */
    static List<URL> classpath(final RenderingEnvironment environment) {
        final List<Path> entries = new ArrayList<>();
        if (Files.isDirectory(environment.enhancedClasses())) {
            entries.add(environment.enhancedClasses());
        }
        entries.addAll(environment.input().analysisEntries());
        entries.addAll(environment.input().classpath());
        return urls(entries);
    }

    /**
     * Returns the own classes of the application: the enhanced classes, if any, and the analysed entries, without the
     * libraries.
     *
     * @param environment rendering environment
     * @return the class path of the own classes
     */
    static List<URL> ownClasses(final RenderingEnvironment environment) {
        final List<Path> entries = new ArrayList<>();
        if (Files.isDirectory(environment.enhancedClasses())) {
            entries.add(environment.enhancedClasses());
        }
        entries.addAll(environment.input().analysisEntries());
        return urls(entries);
    }

    private static List<URL> urls(final List<Path> entries) {
        final List<URL> urls = new ArrayList<>();
        // The static analysis rejects class path entries that do not exist.
        for (final Path entry : entries.stream().filter(Files::exists).toList()) {
            try {
                urls.add(entry.toUri().toURL());
            } catch (final MalformedURLException e) {
                throw new DddlensException(DddlensException.UNREADABLE_CLASSES, "Invalid class path entry " + entry,
                    e);
            }
        }
        return urls;
    }

    /**
     * Returns the packages DomainLifeCycles mirrors: the concrete packages of the scope.
     *
     * @param configuration the configuration
     * @return package names
     */
    static String[] domainPackages(final DddlensConfiguration configuration) {
        return concretePackages(configuration.basePackage(), configuration.scope().packages())
            .toArray(String[]::new);
    }

    private static List<String> excludedPackages(final DddlensConfiguration configuration) {
        return concretePackages(configuration.basePackage(), configuration.scope().ignorePackages());
    }

    /**
     * Converts package patterns to package names for DomainLifeCycles: {@code domain..} becomes
     * {@code <base>.domain}; patterns starting with {@code ..} or containing {@code ..} in the middle cannot be
     * expressed and are skipped.
     */
    private static List<String> concretePackages(final String basePackage, final List<String> patterns) {
        return patterns.stream()
            .map(pattern -> PackagePattern.relativeTo(basePackage, pattern).expression())
            .filter(expression -> !expression.startsWith(".."))
            .map(expression -> expression.endsWith("..") ? expression.substring(0, expression.length() - 2)
                : expression)
            .filter(expression -> !expression.contains(".."))
            .toList();
    }
}
