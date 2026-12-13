package de.kimmlingen.dddlens.application.rolemodel.model;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.OutputFormats;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.model.ClassLinks;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.usecase.ConfiguredAccess;
import de.kimmlingen.dddlens.domain.usecase.UseCaseSelection;
import de.kimmlingen.dddlens.domain.usecase.UseCaseViewSettings;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Project configuration read from {@code dddlens.yaml} (format version 1).
 *
 * @param version     format version
 * @param basePackage prefix for relative class names and package patterns
 * @param scope       packages and types that must have a role or are ignored
 * @param sources     which role sources are read
 * @param heuristics  switched-on heuristics
 * @param rules       pattern rules
 * @param classes     single assignments
 * @param adapters    adapter diagrams
 * @param diagrams    diagram selection
 * @param output      output options
 * @param display     display options for all diagrams, per family and per diagram
 * @param layers      layers of package patterns, before the defaults
 * @param modules     abbreviations of modules by module name
 * @param partitions  parts of the application, relationships between them and concepts of other systems
 * @param mavenModules settings of the Maven modules: diagram, check, layers, library groups
 * @param conventions which conventions hold; all unless the section {@code conventions} switches some off
 * @param tables      settings of single tables by table name
 * @param processes   business processes: whether models are read, patterns of performers and deployments
 */
public record DddlensConfiguration(int version, String basePackage, ScopeConfig scope, SourcesConfig sources,
        HeuristicsConfig heuristics, List<RuleConfig> rules, List<ClassConfig> classes, AdaptersConfig adapters,
        DiagramsConfig diagrams, OutputConfig output, DisplaySettings display, List<LayerConfig> layers,
        Map<String, String> modules, PartitionsConfig partitions, ModuleSettings mavenModules,
        ConventionSettings conventions, Map<String, TableConfig> tables, ProcessesConfig processes) {

    /**
     * Settings of a table.
     *
     * @param handover {@code true} if the table is a handover between use cases whatever the derivation says,
     *                 {@code false} if it never is; {@code null} to let the derivation decide
     */
    public record TableConfig(Boolean handover) {
    }

    /**
     * Creates a configuration without settings of single tables.
     *
     * @param version      format version
     * @param basePackage  base package
     * @param scope        scope
     * @param sources      sources
     * @param heuristics   heuristics
     * @param rules        rules
     * @param classes      single assignments
     * @param adapters     adapters
     * @param diagrams     diagrams
     * @param output       output
     * @param display      display options
     * @param layers       layers
     * @param modules      module abbreviations
     * @param partitions   partitions
     * @param mavenModules Maven module settings
     * @param conventions  conventions
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output, final DisplaySettings display, final List<LayerConfig> layers,
            final Map<String, String> modules, final PartitionsConfig partitions, final ModuleSettings mavenModules,
            final ConventionSettings conventions) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, display,
            layers, modules, partitions, mavenModules, conventions, null);
    }

    /**
     * The tables the configuration switches on or off as handovers between use cases.
     *
     * @return {@code true} or {@code false} by table name, only for tables with a setting
     */
    public Map<String, Boolean> handoverTables() {
        final Map<String, Boolean> result = new TreeMap<>();
        tables.forEach((table, settings) -> {
            if (settings != null && settings.handover() != null) {
                result.put(table, settings.handover());
            }
        });
        return result;
    }

    /**
     * Creates a configuration without the section {@code processes}.
     *
     * @param version      format version
     * @param basePackage  base package
     * @param scope        scope
     * @param sources      sources
     * @param heuristics   heuristics
     * @param rules        rules
     * @param classes      single assignments
     * @param adapters     adapters
     * @param diagrams     diagrams
     * @param output       output
     * @param display      display options
     * @param layers       layers
     * @param modules      module abbreviations
     * @param partitions   partitions
     * @param mavenModules Maven module settings
     * @param conventions  conventions
     * @param tables       settings of tables
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output, final DisplaySettings display, final List<LayerConfig> layers,
            final Map<String, String> modules, final PartitionsConfig partitions, final ModuleSettings mavenModules,
            final ConventionSettings conventions, final Map<String, TableConfig> tables) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, display,
            layers, modules, partitions, mavenModules, conventions, tables, null);
    }

    /**
     * Returns this configuration with another section {@code processes}.
     *
     * @param newProcesses the section
     * @return the configuration
     */
    public DddlensConfiguration withProcesses(final ProcessesConfig newProcesses) {
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, rules, classes, adapters,
            diagrams, output, display, layers, modules, partitions, mavenModules, conventions, tables, newProcesses);
    }

    /** Supported format version. */
    public static final int SUPPORTED_VERSION = 1;

    /**
     * Applies defaults and copies the lists.
     *
     * @param version     format version
     * @param basePackage base package; {@code null} becomes empty
     * @param scope       scope; {@code null} becomes empty
     * @param sources     sources; {@code null} reads all
     * @param heuristics  heuristics; {@code null} switches all off
     * @param rules       rules; {@code null} becomes empty
     * @param classes     single assignments; {@code null} becomes empty
     * @param adapters    adapters; {@code null} disables adapter diagrams
     * @param diagrams    diagrams; {@code null} uses the defaults
     * @param output      output; {@code null} uses the defaults
     * @param display     display options; {@code null} sets none
     * @param layers      layers; {@code null} becomes empty
     * @param modules     module abbreviations; {@code null} becomes empty, order kept
     * @param partitions  partitions; {@code null} becomes {@link PartitionsConfig#NONE}
     * @param mavenModules Maven module settings; {@code null} uses {@link ModuleSettings#defaults()}
     * @param conventions conventions; {@code null} lets all hold
     * @param tables      settings of tables; {@code null} becomes empty
     * @param processes   processes; {@code null} uses {@link ProcessesConfig#DEFAULTS}
     */
    public DddlensConfiguration {
        processes = processes == null ? ProcessesConfig.DEFAULTS : processes;
        tables = tables == null ? Map.of() : java.util.Collections.unmodifiableMap(new TreeMap<>(tables));
        basePackage = basePackage == null ? "" : basePackage;
        scope = scope == null ? new ScopeConfig(null, null, null) : scope;
        sources = sources == null ? SourcesConfig.all() : sources;
        heuristics = heuristics == null ? HeuristicsConfig.none() : heuristics;
        rules = rules == null ? List.of() : List.copyOf(rules);
        classes = classes == null ? List.of() : List.copyOf(classes);
        diagrams = diagrams == null ? DiagramsConfig.defaults() : diagrams;
        output = output == null ? OutputConfig.defaults() : output;
        display = display == null ? DisplaySettings.NONE : display;
        layers = layers == null ? List.of() : List.copyOf(layers);
        modules = modules == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(modules));
        partitions = partitions == null ? PartitionsConfig.NONE : partitions;
        mavenModules = mavenModules == null ? ModuleSettings.defaults() : mavenModules;
        conventions = conventions == null ? ConventionSettings.ALL : conventions;
    }

    /**
     * Creates a configuration in which all conventions hold.
     *
     * @param version      format version
     * @param basePackage  base package
     * @param scope        scope
     * @param sources      sources
     * @param heuristics   heuristics
     * @param rules        rules
     * @param classes      single assignments
     * @param adapters     adapters
     * @param diagrams     diagrams
     * @param output       output
     * @param display      display options
     * @param layers       layers
     * @param modules      module abbreviations
     * @param partitions   partitions
     * @param mavenModules Maven module settings
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output, final DisplaySettings display, final List<LayerConfig> layers,
            final Map<String, String> modules, final PartitionsConfig partitions, final ModuleSettings mavenModules) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, display,
            layers, modules, partitions, mavenModules, null);
    }

    /**
     * Creates a configuration with the default settings of the Maven modules.
     *
     * @param version     format version
     * @param basePackage base package
     * @param scope       scope
     * @param sources     sources
     * @param heuristics  heuristics
     * @param rules       rules
     * @param classes     single assignments
     * @param adapters    adapters
     * @param diagrams    diagrams
     * @param output      output
     * @param display     display options
     * @param layers      layers
     * @param modules     module abbreviations
     * @param partitions  partitions
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output, final DisplaySettings display, final List<LayerConfig> layers,
            final Map<String, String> modules, final PartitionsConfig partitions) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, display,
            layers, modules, partitions, null);
    }

    /**
     * Creates a configuration without declared parts.
     *
     * @param version     format version
     * @param basePackage base package
     * @param scope       scope
     * @param sources     sources
     * @param heuristics  heuristics
     * @param rules       rules
     * @param classes     single assignments
     * @param adapters    adapters
     * @param diagrams    diagrams
     * @param output      output
     * @param display     display options
     * @param layers      layers
     * @param modules     module abbreviations
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output, final DisplaySettings display, final List<LayerConfig> layers,
            final Map<String, String> modules) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, display,
            layers, modules, null);
    }

    /**
     * Creates a configuration without display options, layers and module abbreviations.
     *
     * @param version     format version
     * @param basePackage base package
     * @param scope       scope
     * @param sources     sources
     * @param heuristics  heuristics
     * @param rules       rules
     * @param classes     single assignments
     * @param adapters    adapters
     * @param diagrams    diagrams
     * @param output      output
     */
    public DddlensConfiguration(final int version, final String basePackage, final ScopeConfig scope,
            final SourcesConfig sources, final HeuristicsConfig heuristics, final List<RuleConfig> rules,
            final List<ClassConfig> classes, final AdaptersConfig adapters, final DiagramsConfig diagrams,
            final OutputConfig output) {
        this(version, basePackage, scope, sources, heuristics, rules, classes, adapters, diagrams, output, null,
            null, null, null);
    }

    /**
     * Returns the display options in effect: the settings of the section {@code display}, with the layout of the
     * section {@code output} as default of all domain diagrams.
     *
     * @return the display settings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} if an option is set for a
     *                          family it does not apply to
     */
    public DisplaySettings toDisplaySettings() {
        final List<String> violations = display.violations(List.of());
        if (!violations.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, String.join(" ", violations));
        }
        final String layout = DisplayProfile.AGGREGATES_LEFT.equalsIgnoreCase(output.layout())
            ? DisplayProfile.AGGREGATES_LEFT : DisplayProfile.TOP_DOWN;
        return display.withDefaultLayout(layout);
    }

    /**
     * Returns this configuration with other parts, e.g. with the packages of a convention.
     *
     * @param newPartitions the parts
     * @return the configuration
     */
    public DddlensConfiguration withPartitions(final PartitionsConfig newPartitions) {
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, rules, classes, adapters,
            diagrams, output, display, layers, modules, newPartitions, mavenModules, conventions, tables, processes);
    }

    /**
     * Returns this configuration with other rules and single assignments, e.g. without those a convention covers.
     *
     * @param newRules   the rules
     * @param newClasses the single assignments
     * @return the configuration
     */
    public DddlensConfiguration withRules(final List<RuleConfig> newRules, final List<ClassConfig> newClasses) {
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, newRules, newClasses,
            adapters, diagrams, output, display, layers, modules, partitions, mavenModules, conventions, tables, processes);
    }

    /**
     * Returns this configuration with other conventions, e.g. with a named profile.
     *
     * @param newConventions the conventions
     * @return the configuration
     */
    public DddlensConfiguration withConventions(final ConventionSettings newConventions) {
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, rules, classes, adapters,
            diagrams, output, display, layers, modules, partitions, mavenModules, newConventions, tables, processes);
    }

    /**
     * Returns this configuration with another scope, e.g. with the technical packages of a convention.
     *
     * @param newScope the scope
     * @return the configuration
     */
    public DddlensConfiguration withScope(final ScopeConfig newScope) {
        return new DddlensConfiguration(version, basePackage, newScope, sources, heuristics, rules, classes, adapters,
            diagrams, output, display, layers, modules, partitions, mavenModules, conventions, tables, processes);
    }

    /**
     * Returns this configuration with other display options.
     *
     * @param newDisplay display options
     * @return the configuration
     */
    public DddlensConfiguration withDisplay(final DisplaySettings newDisplay) {
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, rules, classes, adapters,
            diagrams, output, newDisplay, layers, modules, partitions, mavenModules, conventions, tables, processes);
    }

    /**
     * Returns this configuration for a quick run after a correction: the same model, views of the use cases, report
     * and export, but diagrams as text only, without images, sequence diagrams and documentation pages.
     *
     * @return the configuration
     */
    public DddlensConfiguration forQuickRun() {
        final DiagramsConfig lean = new DiagramsConfig(diagrams.overview(), diagrams.perAggregate(),
            diagrams.aggregateFlows(), diagrams.topics(), diagrams.adapters(), false, List.of(),
            diagrams.aggregateFlowsFrom(), diagrams.topicFlowsFrom(), diagrams.excludeAggregates(), diagrams.perArea(),
            false, diagrams.useCases(), diagrams.areaOverviewFrom());
        final OutputConfig text = new OutputConfig(output.directory(), List.of("nomnoml"), output.language(),
            output.layout(), output.fileNames(), output.overviewName(), output.title(), output.reportName(), true,
            output.svg(), output.page(), null);
        return new DddlensConfiguration(version, basePackage, scope, sources, heuristics, rules, classes, adapters,
            lean, text, display, layers, modules, partitions, mavenModules, conventions, tables, processes);
    }

    /**
     * Resolves a class name relative to the base package. A name that is already qualified with the base package or
     * that is a known type stays as it is.
     *
     * @param name  relative or fully qualified class name; nested types may use {@code .} or {@code $}
     * @param known known types, used to decide between relative and absolute names
     * @return the type reference
     */
    public TypeRef resolveType(final String name, final Collection<TypeRef> known) {
        Objects.requireNonNull(name, "name");
        final String relative = basePackage.isEmpty() ? name : basePackage + "." + name;
        for (final String candidate : List.of(relative, name)) {
            final TypeRef exact = TypeRef.of(candidate);
            if (known.contains(exact)) {
                return exact;
            }
            final TypeRef nested = TypeRef.of(nestedBinaryName(candidate, known));
            if (known.contains(nested)) {
                return nested;
            }
        }
        return TypeRef.of(name.startsWith(basePackage + ".") || basePackage.isEmpty() ? name : relative);
    }

    /**
     * Resolves a class name or a package pattern relative to the base package: a pattern ending in {@code ..}
     * stands for the known types in the package and its subpackages, a class name for the type it names.
     *
     * @param nameOrPattern class name, e.g. {@code adapter.out.jpa.OrderAdapter}, or package pattern, e.g.
     *                      {@code adapter.out.messaging..}
     * @param known         known types
     * @return the known types of a pattern in the order given; for a class name the type, also if unknown
     */
    public List<TypeRef> resolveTypes(final String nameOrPattern, final Collection<TypeRef> known) {
        Objects.requireNonNull(nameOrPattern, "nameOrPattern");
        if (!nameOrPattern.endsWith("..")) {
            return List.of(resolveType(nameOrPattern, known));
        }
        final PackagePattern pattern = PackagePattern.relativeTo(basePackage, nameOrPattern);
        return known.stream().filter(type -> pattern.matches(type.packageName())).toList();
    }

    /**
     * Builds the scope of the domain model.
     *
     * @param known known types for resolving ignored classes
     * @return the scope
     */
    public Scope toScope(final Collection<TypeRef> known) {
        final List<PackagePattern> packages = scope.packages().stream()
            .map(pattern -> PackagePattern.relativeTo(basePackage, pattern)).toList();
        final List<PackagePattern> ignored = scope.ignorePackages().stream()
            .map(pattern -> PackagePattern.relativeTo(basePackage, pattern)).toList();
        final var ignoredTypes = java.util.stream.Stream.concat(scope.ignoreClasses().stream(),
                classes.stream().filter(ClassConfig::ignore).map(ClassConfig::className))
            .map(name -> resolveType(name, known))
            .collect(Collectors.toSet());
        return new Scope(packages, ignored, ignoredTypes);
    }

    /**
     * Returns the links between types declared under {@code classes}: shared identities, projections and the
     * aggregates read and written by ports. They apply whatever role wins for the class.
     *
     * @param known known types for resolving the class names
     * @return the links
     */
    public ClassLinks toClassLinks(final Collection<TypeRef> known) {
        final SortedMap<TypeRef, TypeRef> identityOf = new TreeMap<>();
        final SortedMap<TypeRef, SortedSet<TypeRef>> projectionOf = new TreeMap<>();
        final SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom = new TreeMap<>();
        final SortedMap<TypeRef, SortedSet<TypeRef>> writesTo = new TreeMap<>();
        for (final ClassConfig entry : classes) {
            final TypeRef type = resolveType(entry.className(), known);
            if (entry.identityOf() != null) {
                identityOf.put(type, resolveType(entry.identityOf(), known));
            }
            collect(projectionOf, type, entry.projectionOf(), known);
            collect(readsFrom, type, entry.readsFrom(), known);
            collect(writesTo, type, entry.writesTo(), known);
        }
        return new ClassLinks(identityOf, projectionOf, readsFrom, writesTo);
    }

    private void collect(final SortedMap<TypeRef, SortedSet<TypeRef>> links, final TypeRef type,
            final List<String> names, final Collection<TypeRef> known) {
        names.forEach(name -> links.computeIfAbsent(type, key -> new TreeSet<>()).add(resolveType(name, known)));
    }

    private static String nestedBinaryName(final String name, final Collection<TypeRef> known) {
        final String[] parts = name.split("\\.");
        for (int split = parts.length - 1; split > 0; split--) {
            final String outer = String.join(".", java.util.Arrays.copyOfRange(parts, 0, split));
            final String inner = String.join("$", java.util.Arrays.copyOfRange(parts, split, parts.length));
            final String binary = outer + "$" + inner;
            if (known.contains(TypeRef.of(binary))) {
                return binary;
            }
        }
        return name;
    }

    /**
     * Layer of the types below a package pattern.
     *
     * @param pattern      package pattern relative to the base package
     * @param name         name of the layer
     * @param abbreviation abbreviation in front of the class names
     */
    public record LayerConfig(String pattern, String name, String abbreviation) {

        /**
         * Validates the components.
         *
         * @param pattern      pattern; must not be {@code null}
         * @param name         name; must not be {@code null}
         * @param abbreviation abbreviation; must not be {@code null}
         */
        public LayerConfig {
            Objects.requireNonNull(pattern, "pattern");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(abbreviation, "abbreviation");
        }
    }

    /**
     * Scope section.
     *
     * @param packages       package patterns whose types must have a role
     * @param ignorePackages package patterns never assigned or reported
     * @param ignoreClasses  single classes never assigned or reported
     */
    public record ScopeConfig(List<String> packages, List<String> ignorePackages, List<String> ignoreClasses) {

        /**
         * Copies the lists.
         *
         * @param packages       packages; {@code null} becomes empty
         * @param ignorePackages ignored packages; {@code null} becomes empty
         * @param ignoreClasses  ignored classes; {@code null} becomes empty
         */
        public ScopeConfig {
            packages = packages == null ? List.of() : List.copyOf(packages);
            ignorePackages = ignorePackages == null ? List.of() : List.copyOf(ignorePackages);
            ignoreClasses = ignoreClasses == null ? List.of() : List.copyOf(ignoreClasses);
        }
    }

    /**
     * Role sources to read.
     *
     * @param dlcMarkers DLC marker interfaces
     * @param jmolecules jMolecules annotations and interfaces
     * @param yaml       this configuration
     */
    public record SourcesConfig(boolean dlcMarkers, boolean jmolecules, boolean yaml) {

        /**
         * All sources switched on.
         *
         * @return the default
         */
        public static SourcesConfig all() {
            return new SourcesConfig(true, true, true);
        }
    }

    /**
     * Heuristics; all switched off by default.
     *
     * @param inheritRoleToSubtypes a subtype inherits the role of a woven supertype
     */
    public record HeuristicsConfig(boolean inheritRoleToSubtypes) {

        /**
         * All heuristics switched off.
         *
         * @return the default
         */
        public static HeuristicsConfig none() {
            return new HeuristicsConfig(false);
        }
    }

    /**
     * Pattern rule.
     *
     * @param id         identifier used as source reference
     * @param pattern    package pattern relative to the base package
     * @param kind       required kind of type, {@code null} for any
     * @param nameSuffix required suffix of the simple name, {@code null} for any
     * @param supertype  required supertype (relative or qualified), {@code null} for any
     * @param roles      assigned roles (at most one per family)
     * @param priority   priority, higher wins
     * @param query      {@code true} if matching domain commands are queries
     * @param ignore     {@code true} if matching types deliberately have no role ({@code role: IGNORE})
     */
    public record RuleConfig(String id, String pattern, TypeKind kind, String nameSuffix, String supertype,
            List<Role> roles, int priority, boolean query, boolean ignore) {

        /**
         * Copies the roles.
         *
         * @param id         identifier
         * @param pattern    package pattern
         * @param kind       kind
         * @param nameSuffix name suffix
         * @param supertype  supertype
         * @param roles      roles; {@code null} becomes empty
         * @param priority   priority
         * @param query      query flag
         * @param ignore     ignore flag
         */
        public RuleConfig {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }

    /**
     * Single assignment.
     *
     * @param className    relative or qualified class name
     * @param roles        assigned roles (at most one per family); empty if {@code ignore}
     * @param identity     identity field of an aggregate root or entity
     * @param identityOf   aggregate whose identity is shared
     * @param aggregate    aggregate managed by a repository
     * @param valueType    value type of an identity
     * @param readModel    read model returned by a query handler
     * @param projectionOf aggregates a read model is projected from
     * @param readsFrom    aggregates a port reads
     * @param writesTo     aggregates a port writes
     * @param query        {@code true} if a domain command is a query
     * @param ignore       {@code true} to exclude the class from scope
     */
    public record ClassConfig(String className, List<Role> roles, String identity, String identityOf,
            String aggregate, String valueType, String readModel, List<String> projectionOf, List<String> readsFrom,
            List<String> writesTo, boolean query, boolean ignore) {

        /**
         * Copies the lists.
         *
         * @param className    class name
         * @param roles        roles; {@code null} becomes empty
         * @param identity     identity field
         * @param identityOf   identity owner
         * @param aggregate    managed aggregate
         * @param valueType    value type of an identity
         * @param readModel    read model of a query handler
         * @param projectionOf projection sources; {@code null} becomes empty
         * @param readsFrom    read aggregates; {@code null} becomes empty
         * @param writesTo     written aggregates; {@code null} becomes empty
         * @param query        query flag
         * @param ignore       ignore flag
         */
        public ClassConfig {
            Objects.requireNonNull(className, "className");
            roles = roles == null ? List.of() : List.copyOf(roles);
            projectionOf = projectionOf == null ? List.of() : List.copyOf(projectionOf);
            readsFrom = readsFrom == null ? List.of() : List.copyOf(readsFrom);
            writesTo = writesTo == null ? List.of() : List.copyOf(writesTo);
        }
    }

    /**
     * Adapter diagrams.
     *
     * @param apiModelPackage package pattern of generated API models
     * @param inPackage       package pattern of primary adapters
     * @param inExclude       excluded primary adapters
     * @param outPackage      package pattern of secondary adapters
     * @param portPackage     package pattern of secondary ports
     * @param liquibase       class-path directory of Liquibase changelogs, {@code null} if not used
     * @param groups          detail diagrams of secondary adapters by group name
     */
    public record AdaptersConfig(String apiModelPackage, String inPackage, List<String> inExclude, String outPackage,
            String portPackage, String liquibase, Map<String, List<String>> groups) {

        /**
         * Copies the collections.
         *
         * @param apiModelPackage API model package
         * @param inPackage       primary adapter package
         * @param inExclude       excluded primary adapters; {@code null} becomes empty
         * @param outPackage      secondary adapter package
         * @param portPackage     secondary port package
         * @param liquibase       changelog directory
         * @param groups          groups; {@code null} becomes empty, order kept
         */
        public AdaptersConfig {
            inExclude = inExclude == null ? List.of() : List.copyOf(inExclude);
            groups = groups == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(groups));
        }
    }

    /**
     * Diagram selection.
     *
     * @param overview            render the overview
     * @param perAggregate        render one diagram per aggregate root
     * @param aggregateFlows      additional flow targets per aggregate (relative names)
     * @param topics              topic diagrams: name to flow targets (relative names)
     * @param adapters            render adapter diagrams
     * @param sequences           render sequence diagrams
     * @param sequenceEntryPoints services to render sequences for; empty for all command processors
     * @param aggregateFlowsFrom  flow sources per aggregate: types whose outgoing calls are shown (relative names)
     * @param topicFlowsFrom      flow sources per topic (relative names)
     * @param excludeAggregates   aggregates without a diagram of their own (relative names), e.g. covered by a topic
     * @param perArea             render one diagram per area of the domain picture of an application without
     *                            aggregates
     * @param allUseCases         render sequence diagrams for every use case (inbound port), also for reading ones,
     *                            not only for those processing a writing command
     * @param useCases            views of the use cases; on by default
     * @param areaOverviewFrom    from how many areas the domain picture of an application without aggregates becomes
     *                            an overview of its areas, the whole picture then an additional file; 0 for never
     */
    public record DiagramsConfig(boolean overview, boolean perAggregate, Map<String, List<String>> aggregateFlows,
            Map<String, List<String>> topics, boolean adapters, boolean sequences, List<String> sequenceEntryPoints,
            Map<String, List<String>> aggregateFlowsFrom, Map<String, List<String>> topicFlowsFrom,
            List<String> excludeAggregates, boolean perArea, boolean allUseCases, UseCasesConfig useCases,
            int areaOverviewFrom) {

        /** From how many areas the domain picture becomes an overview of its areas unless configured otherwise. */
        public static final int AREA_OVERVIEW_FROM = 40;

        /**
         * Creates a selection with the default threshold of the overview of areas.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows
         * @param topics              topics
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points
         * @param aggregateFlowsFrom  flow sources per aggregate
         * @param topicFlowsFrom      flow sources per topic
         * @param excludeAggregates   excluded aggregates
         * @param perArea             diagram per area of the domain picture
         * @param allUseCases         sequence diagrams for every use case
         * @param useCases            views of the use cases
         */
        public DiagramsConfig(final boolean overview, final boolean perAggregate,
                final Map<String, List<String>> aggregateFlows, final Map<String, List<String>> topics,
                final boolean adapters, final boolean sequences, final List<String> sequenceEntryPoints,
                final Map<String, List<String>> aggregateFlowsFrom, final Map<String, List<String>> topicFlowsFrom,
                final List<String> excludeAggregates, final boolean perArea, final boolean allUseCases,
                final UseCasesConfig useCases) {
            this(overview, perAggregate, aggregateFlows, topics, adapters, sequences, sequenceEntryPoints,
                aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, perArea, allUseCases, useCases,
                AREA_OVERVIEW_FROM);
        }

        /**
         * Returns the same selection with another threshold of the overview of areas.
         *
         * @param from from how many areas; 0 for never
         * @return the selection
         */
        public DiagramsConfig withAreaOverviewFrom(final int from) {
            return new DiagramsConfig(overview, perAggregate, aggregateFlows, topics, adapters, sequences,
                sequenceEntryPoints, aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, perArea, allUseCases,
                useCases, from);
        }

        /**
         * Copies the collections; without settings of the use case views their defaults apply.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows; {@code null} becomes empty
         * @param topics              topics; {@code null} becomes empty, order kept
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points; {@code null} becomes empty
         * @param aggregateFlowsFrom  flow sources per aggregate; {@code null} becomes empty
         * @param topicFlowsFrom      flow sources per topic; {@code null} becomes empty
         * @param excludeAggregates   excluded aggregates; {@code null} becomes empty
         * @param perArea             diagram per area of the domain picture that a use case leads to
         * @param allUseCases         sequence diagrams for every use case
         * @param useCases            views of the use cases; {@code null} becomes the defaults
         * @param areaOverviewFrom    threshold of the overview of areas; negative becomes 0
         */
        public DiagramsConfig {
            areaOverviewFrom = Math.max(0, areaOverviewFrom);
            aggregateFlows = copy(aggregateFlows);
            topics = copy(topics);
            sequenceEntryPoints = sequenceEntryPoints == null ? List.of() : List.copyOf(sequenceEntryPoints);
            aggregateFlowsFrom = copy(aggregateFlowsFrom);
            topicFlowsFrom = copy(topicFlowsFrom);
            excludeAggregates = excludeAggregates == null ? List.of() : List.copyOf(excludeAggregates);
            useCases = useCases == null ? UseCasesConfig.defaults() : useCases;
        }

        /**
         * Creates a selection with the default views of the use cases.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows
         * @param topics              topics
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points
         * @param aggregateFlowsFrom  flow sources per aggregate
         * @param topicFlowsFrom      flow sources per topic
         * @param excludeAggregates   excluded aggregates
         * @param perArea             diagram per area of the domain picture
         * @param allUseCases         sequence diagrams for every use case
         */
        public DiagramsConfig(final boolean overview, final boolean perAggregate,
                final Map<String, List<String>> aggregateFlows, final Map<String, List<String>> topics,
                final boolean adapters, final boolean sequences, final List<String> sequenceEntryPoints,
                final Map<String, List<String>> aggregateFlowsFrom, final Map<String, List<String>> topicFlowsFrom,
                final List<String> excludeAggregates, final boolean perArea, final boolean allUseCases) {
            this(overview, perAggregate, aggregateFlows, topics, adapters, sequences, sequenceEntryPoints,
                aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, perArea, allUseCases, null);
        }

        /**
         * Returns the same selection with other settings of the use case views.
         *
         * @param settings the settings
         * @return the selection
         */
        public DiagramsConfig withUseCases(final UseCasesConfig settings) {
            return new DiagramsConfig(overview, perAggregate, aggregateFlows, topics, adapters, sequences,
                sequenceEntryPoints, aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, perArea, allUseCases,
                settings, areaOverviewFrom);
        }

        /**
         * Creates a selection with sequence diagrams only for writing commands.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows
         * @param topics              topics
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points
         * @param aggregateFlowsFrom  flow sources per aggregate
         * @param topicFlowsFrom      flow sources per topic
         * @param excludeAggregates   excluded aggregates
         * @param perArea             diagram per area of the domain picture
         */
        public DiagramsConfig(final boolean overview, final boolean perAggregate,
                final Map<String, List<String>> aggregateFlows, final Map<String, List<String>> topics,
                final boolean adapters, final boolean sequences, final List<String> sequenceEntryPoints,
                final Map<String, List<String>> aggregateFlowsFrom, final Map<String, List<String>> topicFlowsFrom,
                final List<String> excludeAggregates, final boolean perArea) {
            this(overview, perAggregate, aggregateFlows, topics, adapters, sequences, sequenceEntryPoints,
                aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, perArea, false);
        }

        /**
         * Creates a selection with one diagram per area of the domain picture.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows
         * @param topics              topics
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points
         * @param aggregateFlowsFrom  flow sources per aggregate
         * @param topicFlowsFrom      flow sources per topic
         * @param excludeAggregates   excluded aggregates
         */
        public DiagramsConfig(final boolean overview, final boolean perAggregate,
                final Map<String, List<String>> aggregateFlows, final Map<String, List<String>> topics,
                final boolean adapters, final boolean sequences, final List<String> sequenceEntryPoints,
                final Map<String, List<String>> aggregateFlowsFrom, final Map<String, List<String>> topicFlowsFrom,
                final List<String> excludeAggregates) {
            this(overview, perAggregate, aggregateFlows, topics, adapters, sequences, sequenceEntryPoints,
                aggregateFlowsFrom, topicFlowsFrom, excludeAggregates, true);
        }

        /**
         * Creates a selection without flow sources and excluded aggregates.
         *
         * @param overview            overview
         * @param perAggregate        per aggregate
         * @param aggregateFlows      flows
         * @param topics              topics
         * @param adapters            adapter diagrams
         * @param sequences           sequence diagrams
         * @param sequenceEntryPoints entry points
         */
        public DiagramsConfig(final boolean overview, final boolean perAggregate,
                final Map<String, List<String>> aggregateFlows, final Map<String, List<String>> topics,
                final boolean adapters, final boolean sequences, final List<String> sequenceEntryPoints) {
            this(overview, perAggregate, aggregateFlows, topics, adapters, sequences, sequenceEntryPoints, null, null,
                null);
        }

        /**
         * Default selection: overview and one diagram per aggregate.
         *
         * @return the defaults
         */
        public static DiagramsConfig defaults() {
            return new DiagramsConfig(true, true, null, null, false, false, null);
        }

        private static Map<String, List<String>> copy(final Map<String, List<String>> map) {
            return map == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(map));
        }
    }

    /**
     * Output options.
     *
     * @param directory    output directory; not used by the Maven plugin, whose parameter {@code outputDirectory} decides
     * @param formats      formats ({@code nomnoml}, {@code plantuml}, {@code html}, {@code svg})
     * @param language     label language ({@code en} or {@code de})
     * @param layout       {@code TOP_DOWN} or {@code AGGREGATES_LEFT} (domain diagrams with aggregates on the left)
     * @param fileNames    file naming scheme ({@code default} or {@code legacy-de})
     * @param overviewName base file name of the overview diagram
     * @param title        title of the overview page and prefix of diagram titles; empty for none
     * @param reportName   file name of the assignment report, {@code null} for the default of the naming scheme
     * @param modelExport  write the machine-readable model export
     * @param svg          how the images are rendered; used only with the format {@code svg}
     * @param page         diagram page with the images; written only with the format {@code svg}
     * @param documentation documentation pages next to handwritten documentation
     */
    public record OutputConfig(String directory, List<String> formats, String language, String layout,
            String fileNames, String overviewName, String title, String reportName, boolean modelExport,
            ImageSettings svg, PageSettings page, DocumentationSettings documentation) {

        /** Format of the images. */
        public static final String SVG = "svg";

        /**
         * Applies defaults.
         *
         * @param directory    directory
         * @param formats      formats; {@code null} becomes {@link OutputFormats#DEFAULT}, nomnoml, plantuml, html, svg
         * @param language     language; {@code null} becomes {@code en}
         * @param layout       layout; {@code null} becomes {@code TOP_DOWN}
         * @param fileNames    naming scheme; {@code null} becomes {@code default}
         * @param overviewName overview name; {@code null} becomes {@code overview}
         * @param title        title; {@code null} becomes empty
         * @param reportName   report file name; {@code null} keeps the default of the naming scheme
         * @param modelExport  model export
         * @param svg          image settings; {@code null} becomes the defaults
         * @param page         diagram page; {@code null} becomes the default page in the file name of the naming
         *                     scheme ({@code diagramme.md} for {@code legacy-de})
         * @param documentation documentation pages; {@code null} becomes switched off
         */
        public OutputConfig {
            formats = formats == null ? OutputFormats.DEFAULT : List.copyOf(formats);
            language = language == null ? "en" : language;
            layout = layout == null ? "TOP_DOWN" : layout;
            fileNames = fileNames == null ? "default" : fileNames;
            overviewName = overviewName == null ? "overview" : overviewName;
            title = title == null ? "" : title;
            svg = svg == null ? ImageSettings.defaults() : svg;
            page = page == null ? PageSettings.defaults().withName(defaultPageName(fileNames)) : page;
            documentation = documentation == null ? DocumentationSettings.off() : documentation;
        }

        /**
         * Creates output options without documentation pages.
         *
         * @param directory    directory
         * @param formats      formats
         * @param language     language
         * @param layout       layout
         * @param fileNames    naming scheme
         * @param overviewName overview name
         * @param title        title
         * @param reportName   report file name
         * @param modelExport  model export
         * @param svg          image settings
         * @param page         diagram page
         */
        public OutputConfig(final String directory, final List<String> formats, final String language,
                final String layout, final String fileNames, final String overviewName, final String title,
                final String reportName, final boolean modelExport, final ImageSettings svg,
                final PageSettings page) {
            this(directory, formats, language, layout, fileNames, overviewName, title, reportName, modelExport, svg,
                page, null);
        }

        /**
         * Returns these options with other documentation pages.
         *
         * @param settings the settings of the pages
         * @return the options
         */
        public OutputConfig withDocumentation(final DocumentationSettings settings) {
            return new OutputConfig(directory, formats, language, layout, fileNames, overviewName, title, reportName,
                modelExport, svg, page, settings);
        }

        /**
         * Creates output options without settings for images and diagram page.
         *
         * @param directory    directory
         * @param formats      formats
         * @param language     language
         * @param layout       layout
         * @param fileNames    naming scheme
         * @param overviewName overview name
         * @param title        title
         * @param reportName   report file name
         * @param modelExport  model export
         */
        public OutputConfig(final String directory, final List<String> formats, final String language,
                final String layout, final String fileNames, final String overviewName, final String title,
                final String reportName, final boolean modelExport) {
            this(directory, formats, language, layout, fileNames, overviewName, title, reportName, modelExport, null,
                null);
        }

        /**
         * Returns the file name of the diagram page of a naming scheme.
         *
         * @param fileNames naming scheme
         * @return {@code diagramme.md} for {@code legacy-de}, otherwise {@code diagrams.md}
         */
        public static String defaultPageName(final String fileNames) {
            return "legacy-de".equalsIgnoreCase(fileNames) ? "diagramme.md" : PageSettings.DEFAULT_NAME;
        }

        /**
         * Tells whether images are rendered.
         *
         * @return {@code true} with the format {@code svg}
         */
        public boolean rendersImages() {
            return formats.contains(SVG);
        }

        /**
         * Tells whether the diagram page is written.
         *
         * @return {@code true} with the format {@code svg} and the page switched on
         */
        public boolean writesPage() {
            return rendersImages() && page.enabled();
        }

        /**
         * Creates output options that write the model export.
         *
         * @param directory    directory
         * @param formats      formats
         * @param language     language
         * @param layout       layout
         * @param fileNames    naming scheme
         * @param overviewName overview name
         * @param title        title
         * @param reportName   report file name
         */
        public OutputConfig(final String directory, final List<String> formats, final String language,
                final String layout, final String fileNames, final String overviewName, final String title,
                final String reportName) {
            this(directory, formats, language, layout, fileNames, overviewName, title, reportName, true);
        }

        /**
         * Default output options.
         *
         * @return the defaults
         */
        public static OutputConfig defaults() {
            return new OutputConfig(null, null, null, null, null, null, null, null);
        }

        /**
         * Returns the full title of a diagram.
         *
         * @param label label of the diagram
         * @return title prefix and label, or the label alone without prefix
         */
        public String titleOf(final String label) {
            return title.isEmpty() ? label : title + " – " + label;
        }
    }

    /**
     * Settings of the views of the use cases, with the names of entries as written in the configuration (relative to
     * the base package or qualified).
     *
     * @param enabled                 views are made; the default
     * @param select                  which use cases: {@code all} or {@code writing}
     * @param include                 only these entries, if any are named
     * @param exclude                 these entries never
     * @param maxParticipantsPerLayer above this number of participants in a layer the diagram condenses them
     * @param access                  access of port methods to their tables, instead of the access derived from names
     */
    public record UseCasesConfig(boolean enabled, UseCaseSelection select, List<String> include,
            List<String> exclude, int maxParticipantsPerLayer, List<AccessConfig> access) {

        /**
         * Validates the values and copies the lists.
         *
         * @param enabled                 switched on
         * @param select                  selection or {@code null} for all
         * @param include                 entries or {@code null}
         * @param exclude                 entries or {@code null}
         * @param maxParticipantsPerLayer greater than zero
         * @param access                  settings or {@code null}
         */
        public UseCasesConfig {
            select = select == null ? UseCaseSelection.ALL : select;
            include = include == null ? List.of() : List.copyOf(include);
            exclude = exclude == null ? List.of() : List.copyOf(exclude);
            access = access == null ? List.of() : List.copyOf(access);
            if (maxParticipantsPerLayer <= 0) {
                throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                    "diagrams.useCases.maxParticipantsPerLayer must be greater than 0, not " + maxParticipantsPerLayer);
            }
        }

        /**
         * Creates the settings without access settings.
         *
         * @param enabled                 switched on
         * @param select                  selection or {@code null} for all
         * @param include                 entries or {@code null}
         * @param exclude                 entries or {@code null}
         * @param maxParticipantsPerLayer greater than zero
         */
        public UseCasesConfig(final boolean enabled, final UseCaseSelection select, final List<String> include,
                final List<String> exclude, final int maxParticipantsPerLayer) {
            this(enabled, select, include, exclude, maxParticipantsPerLayer, null);
        }

        /**
         * Returns the defaults: on, all use cases.
         *
         * @return the settings
         */
        public static UseCasesConfig defaults() {
            return new UseCasesConfig(true, UseCaseSelection.ALL, null, null,
                UseCaseViewSettings.DEFAULT_MAX_PARTICIPANTS);
        }

        /**
         * Returns the settings switched off.
         *
         * @return the settings
         */
        public static UseCasesConfig off() {
            return new UseCasesConfig(false, UseCaseSelection.ALL, null, null,
                UseCaseViewSettings.DEFAULT_MAX_PARTICIPANTS);
        }
    }

    /**
     * The access of a port method to its tables, as written in the configuration.
     *
     * @param method the port method as {@code Type.method}; the type relative to the base package or qualified
     * @param access {@code read}, {@code write} or {@code none} for all tables of the method; {@code null} if only
     *               tables are set
     * @param tables exceptions by table name, with the same values
     */
    public record AccessConfig(String method, ConfiguredAccess access, Map<String, ConfiguredAccess> tables) {

        /**
         * Validates the entry and copies the exceptions.
         *
         * @param method {@code Type.method}
         * @param access access or {@code null}
         * @param tables exceptions or {@code null}
         */
        public AccessConfig {
            if (method == null || method.isBlank() || method.lastIndexOf('.') <= 0
                || method.lastIndexOf('.') == method.length() - 1) {
                throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                    "diagrams.useCases.access: method must be written as Type.method, not " + method);
            }
            tables = tables == null ? Map.of() : Map.copyOf(tables);
            if (access == null && tables.isEmpty()) {
                throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                    "diagrams.useCases.access: " + method + " needs access or tables");
            }
        }

        /**
         * Returns the name of the type.
         *
         * @return the part before the last dot
         */
        public String type() {
            return method.substring(0, method.lastIndexOf('.'));
        }

        /**
         * Returns the name of the method.
         *
         * @return the part after the last dot
         */
        public String methodName() {
            return method.substring(method.lastIndexOf('.') + 1);
        }

        /**
         * Reads a value of the configuration.
         *
         * @param value {@code read}, {@code write} or {@code none}, in any case
         * @param where where the value stands, for the message
         * @return the access
         * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} for another value
         */
        public static ConfiguredAccess parse(final String value, final String where) {
            try {
                return ConfiguredAccess.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (final RuntimeException e) {
                throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                    where + " must be read, write or none, not " + value);
            }
        }
    }
}
