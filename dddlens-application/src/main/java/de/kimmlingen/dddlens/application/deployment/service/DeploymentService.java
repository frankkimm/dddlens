package de.kimmlingen.dddlens.application.deployment.service;

import de.kimmlingen.dddlens.application.deployment.model.DeploymentOutcome;
import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.CatalogPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.ConfigurationFlow;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryCheck;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentAssignment;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.MeshCheck;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.Reachability;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.deployment.TemplateLines;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.source.SourceLinks;
import de.kimmlingen.dddlens.domain.system.CatalogCheck;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Adds the deliveries and the catalogue of a workspace to its system: fetches the states the workspace and the
 * definitions name, reads the definitions, checks them, renders the charts of the deliveries that belong to an
 * application of the workspace, interprets and assigns the resources and reads the catalogue. What it gathered is kept
 * per workspace for the run, because fetching and rendering take their time.
 */
public class DeploymentService {

    /** Name of the catalogue file in the folder of an application. */
    public static final String CATALOG_FILE = "catalog-info.yaml";

    /** What makes the missing dependencies of a chart part of the rendering. */
    private static final String DEPENDENCY_HINT = ". Run helm dependency build in the folder of the chart beforehand, "
        + "then dddlens renders the dependencies along";
    private static final int DEEPEST_NESTING = 5;

    private final DeploymentSourcesPort sources;
    private final DeploymentAnalysisPort analysis;
    private final CatalogPort catalogs;
    private final DeliveryCheck check = new DeliveryCheck();
    private final Map<Workspace, DeploymentOutcome> gathered = new HashMap<>();
    private final Map<Workspace, Map<String, List<String>>> lines = new HashMap<>();
    private final Map<Workspace, Map<String, FetchedState>> fetchedStates = new HashMap<>();
    private final ConfigurationFlow flow;
    private final Reachability reachability;
    private final MeshCheck mesh = new MeshCheck();

    /**
     * Creates the service without names of environment variables for the keys of the configuration.
     *
     * @param sources  fetching and reading of the states
     * @param analysis the extensions for deliveries
     * @param catalogs the extensions for catalogues
     */
    public DeploymentService(final DeploymentSourcesPort sources, final DeploymentAnalysisPort analysis,
            final CatalogPort catalogs) {
        this(sources, analysis, catalogs, key -> List.of());
    }

    /**
     * Creates the service without paths of management endpoints.
     *
     * @param sources          fetching and reading of the states
     * @param analysis         the extensions for deliveries
     * @param catalogs         the extensions for catalogues
     * @param environmentNames the names of the environment variables that set a key of the configuration
     */
    public DeploymentService(final DeploymentSourcesPort sources, final DeploymentAnalysisPort analysis,
            final CatalogPort catalogs, final Function<String, List<String>> environmentNames) {
        this(sources, analysis, catalogs, environmentNames, List.of());
    }

    /**
     * Creates the service.
     *
     * @param sources          fetching and reading of the states
     * @param analysis         the extensions for deliveries
     * @param catalogs         the extensions for catalogues
     * @param environmentNames the names of the environment variables that set a key of the configuration, as the
     *                         language of the applications looks them up
     * @param managementPaths  path prefixes of the management endpoints the technologies of the applications offer
     */
    public DeploymentService(final DeploymentSourcesPort sources, final DeploymentAnalysisPort analysis,
            final CatalogPort catalogs, final Function<String, List<String>> environmentNames,
            final List<String> managementPaths) {
        this.sources = Objects.requireNonNull(sources, "sources");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
        this.catalogs = Objects.requireNonNull(catalogs, "catalogs");
        this.flow = new ConfigurationFlow(environmentNames);
        this.reachability = new Reachability(managementPaths);
    }

    /**
     * Gathers the deliveries of a workspace with the options of the run and keeps them for the run.
     *
     * @param workspace the whole workspace
     * @param checkouts folder for copies; {@code null} for that of the workspace
     * @param fetch     {@code false} to use existing copies only
     * @return what was gathered
     */
    public synchronized DeploymentOutcome prepare(final Workspace workspace, final Path checkouts,
            final boolean fetch) {
        final DeploymentOutcome outcome = gather(workspace, checkouts == null ? workspace.checkouts() : checkouts,
            fetch);
        gathered.put(workspace, outcome);
        return outcome;
    }

    /**
     * The catalogue of a workspace, gathering the deliveries and the catalogue first unless the run did.
     *
     * @param workspace the whole workspace
     * @return the catalogue; {@code null} if the workspace names no deliveries and no catalogue
     */
    public synchronized Catalog catalog(final Workspace workspace) {
        if (!workspace.deployment().any()) {
            return null;
        }
        return gathered.computeIfAbsent(workspace, key -> gather(key, key.checkouts(), true)).catalog();
    }

    /**
     * Adds the deliveries and the catalogue to a system, gathering them first unless the run did.
     *
     * @param workspace the whole workspace
     * @param system    the system
     * @return the system with deliveries, catalogue and their findings; unchanged if the workspace names neither
     */
    public synchronized SystemModel apply(final Workspace workspace, final SystemModel system) {
        if (!workspace.deployment().any()) {
            return system;
        }
        final DeploymentOutcome outcome = gathered.computeIfAbsent(workspace,
            key -> gather(key, key.checkouts(), true));
        final boolean strict = workspace.system().strict();
        final List<SystemFinding> findings = new ArrayList<>(outcome.findings());
        final DeploymentModel deployment = configured(outcome.deployment(), system,
            lines.getOrDefault(workspace, Map.of()), findings);
        findings.addAll(CatalogCheck.check(system.withDeployment(deployment, outcome.catalog(), List.of())));
        return system.withDeployment(deployment, outcome.catalog(), findings.stream()
            .map(finding -> finding.inMode(strict)).toList());
    }

    /**
     * The deliveries with the values of the properties the applications read per environment; a property without
     * value adds a finding.
     */
    private DeploymentModel configured(final DeploymentModel deployment, final SystemModel system,
            final Map<String, List<String>> valueLines, final List<SystemFinding> findings) {
        if (deployment.deliveries().isEmpty()) {
            return deployment;
        }
        final List<PropertyValues> values = new ArrayList<>();
        final Map<String, List<String>> operations = new TreeMap<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof SystemParticipant.ApplicationParticipant application) {
                operations.put(application.name(), application.offered().stream()
                    .flatMap(offered -> offered.operations().stream()).filter(operation -> operation.http() != null)
                    .map(operation -> operation.http().method() + " " + operation.http().path()).distinct()
                    .toList());
                final List<ConfigurationFlow.Property> properties = properties(application.channels(),
                    application.configuration());
                if (properties.isEmpty()) {
                    continue;
                }
                final ConfigurationFlow.Result result = flow.flow(application.name(), properties,
                    deployment.deliveries(), source -> valueLines.getOrDefault(lineKey(source.repository(),
                        source.ref(), source.path()), List.of()));
                result.values().stream().filter(value -> !value.values().isEmpty()).forEach(values::add);
                findings.addAll(result.findings());
            }
        }
        final Reachability.Result reached = reachability.analyse(deployment.deliveries(), operations);
        findings.addAll(reached.findings());
        final MeshCheck.Result meshed = mesh.check(deployment.deliveries(), calls(system));
        findings.addAll(meshed.findings());
        return deployment.withAnalyses(values, reached.reaches(), meshed.rules());
    }

    /** The calls of the system from the code: each connection of a client with what its client declares. */
    private static List<MeshCheck.Call> calls(final SystemModel system) {
        final Map<String, UsedInterface> clients = new HashMap<>();
        system.participants().stream().filter(SystemParticipant.ApplicationParticipant.class::isInstance)
            .map(SystemParticipant.ApplicationParticipant.class::cast)
            .forEach(application -> application.clients().forEach(client -> clients.putIfAbsent(
                application.name() + "|" + client.client().qualifiedName(), client)));
        final List<MeshCheck.Call> calls = new ArrayList<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            final UsedInterface client = relation.from().type() == null ? null
                : clients.get(relation.from().participant() + "|" + relation.from().type().qualifiedName());
            if (client == null || relation.to().participant().equals(relation.from().participant())) {
                continue;
            }
            final String host = host(client.target());
            calls.add(new MeshCheck.Call(relation.from().participant(), relation.to().participant(),
                host == null ? List.of() : List.of(host), client.resilience()));
        }
        return calls.stream().distinct().toList();
    }

    /** The host of an address in the code, e.g. {@code tax.example.org} of {@code https://tax.example.org/v1}. */
    private static String host(final String target) {
        if (target == null || !target.contains("://")) {
            return null;
        }
        final String rest = target.substring(target.indexOf("://") + 3);
        final String host = rest.split("[/:?]")[0];
        return host.isBlank() || host.contains("$") || host.contains("{") ? null : host;
    }

    /**
     * The keys of the configuration an application reads: those of its channels, each with the channels it names, and
     * those its code reads or its configuration files take from outside, each with the places in the code that read it
     * and the default the code names.
     */
    private static List<ConfigurationFlow.Property> properties(final List<MessageChannel> channels,
            final List<ConfigurationRead> configuration) {
        final Map<String, ConfigurationValue> settings = new TreeMap<>();
        final Map<String, List<String>> named = new HashMap<>();
        for (final MessageChannel channel : channels) {
            final List<ConfigurationValue> read = new ArrayList<>();
            if (channel.configuration() != null) {
                read.add(channel.configuration());
            }
            if (channel.destination() != null && channel.destination().choice() != null) {
                read.add(channel.destination().choice().setting());
            }
            for (final ConfigurationValue setting : read) {
                settings.merge(setting.key(), setting, (first, second) -> first.with(second.values()));
                named.computeIfAbsent(setting.key(), key -> new ArrayList<>()).add(channel.name());
            }
        }
        final Map<String, ConfigurationRead> read = new HashMap<>();
        for (final ConfigurationRead entry : configuration) {
            read.put(entry.key(), entry);
            settings.merge(entry.key(), entry.setting(), (first, second) -> first.with(second.values()));
        }
        return settings.values().stream().map(setting -> {
            final ConfigurationRead entry = read.get(setting.key());
            // a channel names its key; its value comes from the files or the environment as before
            return entry == null ? new ConfigurationFlow.Property(setting, named.get(setting.key()))
                : new ConfigurationFlow.Property(setting, named.get(setting.key()), entry.readers().stream()
                    .map(reader -> reader.type().qualifiedName() + "#" + reader.member()).toList(),
                    entry.codeDefault());
        }).toList();
    }

    private static String lineKey(final String repository, final String ref, final String path) {
        return repository + "|" + ref + "|" + path;
    }

    /**
     * The copies of the repositories the last run fetched for the deliveries of a workspace, by the state the places
     * name: the branch or tag as written and the commit of the copy.
     *
     * @param workspace the workspace
     * @return the copies; none before a run
     */
    public synchronized SourceCopies copies(final Workspace workspace) {
        final Map<String, Path> copies = new HashMap<>();
        fetchedStates.getOrDefault(workspace, Map.of()).forEach((key, state) -> {
            if (state.available() && state.directory() != null) {
                final String repository = key.substring(0, key.lastIndexOf('|'));
                copies.put(SourceCopies.key(repository, key.substring(key.lastIndexOf('|') + 1)), state.directory());
                if (!state.commit().isEmpty()) {
                    copies.put(SourceCopies.key(repository, state.commit()), state.directory());
                }
            }
        });
        return new SourceCopies(copies);
    }

    /**
     * Forgets what was gathered, so that the next run fetches and renders again.
     */
    public synchronized void forget() {
        gathered.clear();
        lines.clear();
        fetchedStates.clear();
    }

    private DeploymentOutcome gather(final Workspace workspace, final Path checkouts, final boolean fetch) {
        final DeploymentSettings settings = workspace.deployment();
        if (!settings.any()) {
            return DeploymentOutcome.NONE;
        }
        final Run run = new Run(settings, checkouts, fetch, workspace.file().toAbsolutePath().getParent());
        lines.put(workspace, run.valueLines);
        fetchedStates.put(workspace, run.fetched);
        final Catalog catalog = catalog(workspace, run);
        if (!settings.enabled()) {
            return new DeploymentOutcome(null, catalog, run.findings);
        }
        if (!analysis.available()) {
            run.findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_NOT_RENDERED, "",
                workspace.file().getFileName().toString(), "The workspace names deliveries, but no extension for"
                    + " deliveries is loaded" + (analysis.unavailable().isEmpty() ? "" : ": "
                        + analysis.unavailable())));
            return new DeploymentOutcome(null, catalog, run.findings);
        }
        final List<DeliveryDefinition> definitions = definitions(run);
        final DeploymentAssignment assignment = new DeploymentAssignment(workspace.applications().stream()
            .map(Application::name).toList(), settings.hints(), catalog);
        final List<Delivery> deliveries = new ArrayList<>();
        final Set<String> usedValues = new HashSet<>();
        final Set<String> neighbours = new LinkedHashSet<>();
        // a chart the workspace file names is always delivered; definitions found in a repository only when they
        // belong to an application of the workspace
        final List<DeliveryDefinition> candidates = definitions.stream().filter(definition -> definition.kind()
            != DeliveryDefinition.Kind.AGGREGATE && (run.named.containsKey(definition.name())
                || assignment.candidate(definition))).toList();
        final int total = candidates.stream().mapToInt(definition -> definition.charts().size()).sum();
        final WorkProgress progress = WorkProgress.current();
        for (final DeliveryDefinition definition : candidates) {
            for (final DeliveryDefinition.Source chart : definition.charts()) {
                progress.worked(deliveries.size(), total, definition.name());
                deliveries.add(delivery(definition, chart, run, usedValues, neighbours));
                progress.worked(deliveries.size(), total, null);
            }
        }
        run.findings.addAll(check.duplicates(deliveries));
        run.findings.addAll(check.notDelivered(neighbours, usedValues));
        final DeploymentAssignment.Result assigned = assignment.assign(deliveries);
        run.findings.addAll(assigned.findings());
        assigned.deliveries().forEach(delivery -> run.findings.addAll(check.rendered(delivery)));
        final Set<String> kinds = new HashSet<>(ResourceIcon.SOURCE_KINDS);
        assigned.deliveries().forEach(delivery -> delivery.resources().forEach(resource -> kinds.add(
            resource.kind())));
        final Map<String, ResourceIcon> icons = new TreeMap<>(analysis.icons());
        icons.keySet().retainAll(kinds);
        final Map<String, Environment> environments = new LinkedHashMap<>();
        for (final Delivery delivery : assigned.deliveries()) {
            environments.putIfAbsent(delivery.environment(), run.environments.get(delivery.environment()));
        }
        return new DeploymentOutcome(new DeploymentModel(definitions, new ArrayList<>(environments.values()),
            assigned.deliveries(), icons, null, null, null), catalog, run.findings);
    }

    /** Reads the definitions of all sources, following folders of further definitions. */
    private List<DeliveryDefinition> definitions(final Run run) {
        final List<DeliveryDefinition> result = new ArrayList<>();
        for (final DeploymentSettings.Source source : run.settings.sources()) {
            final FetchedState state = run.fetch(source.repository(), source.ref());
            if (!state.available()) {
                run.findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_REFERENCE_MISSING, "",
                    source.repository() + "@" + source.ref(), "The source of deliveries " + source.repository()
                        + " cannot be read at " + source.ref() + ": " + state.message()));
                continue;
            }
            if (!source.paths().isEmpty() || source.charts().isEmpty()) {
                result.addAll(analysis.definitions(new DefinitionFiles(source.repository(), source.ref(),
                    sources.files(state.directory(), source.paths()))));
            }
            for (final DeploymentSettings.ChartSetting chart : source.charts()) {
                for (final DeploymentSettings.ChartEnvironment environment : chart.environments()) {
                    // a file of plain manifests gives its name without the extension
                    final String name = last(chart.path()).replaceFirst("(?i)\\.ya?ml$", "") + "-"
                        + environment.name();
                    run.named.put(name, environment.name());
                    result.add(new DeliveryDefinition(name, DeliveryDefinition.Kind.SINGLE, List.of(new DeliveryDefinition.Source(source.repository(),
                            source.ref(), chart.path(), environment.values().stream().map(values ->
                                new DeliveryDefinition.ValuesReference(source.repository(), source.ref(), values))
                                .toList(), false, null)), environment.namespace(), null, null,
                        new DeliveryDefinition.Origin(source.repository(), source.ref(), "", 0), null));
                }
            }
        }
        final Deque<Nested> open = new ArrayDeque<>();
        result.stream().filter(definition -> definition.kind() == DeliveryDefinition.Kind.AGGREGATE)
            .forEach(definition -> open.add(new Nested(definition, 1)));
        final Set<String> visited = new HashSet<>();
        while (!open.isEmpty()) {
            final Nested nested = open.poll();
            for (final DeliveryDefinition.Source folder : nested.definition().sources()) {
                final String key = folder.repository() + "|" + folder.ref() + "|" + folder.path();
                if (folder.path() == null || nested.depth() > DEEPEST_NESTING || !visited.add(key)) {
                    continue;
                }
                final FetchedState state = run.fetch(folder.repository(), folder.ref());
                if (!state.available()) {
                    run.findings.add(check.missing(nested.definition(), "the state " + folder.ref() + " of "
                        + folder.repository(), state.message()));
                    continue;
                }
                for (final DeliveryDefinition child : analysis.definitions(new DefinitionFiles(folder.repository(),
                    folder.ref(), sources.files(state.directory(), List.of(folder.path()))))) {
                    final DeliveryDefinition defined = child.withParent(nested.definition().name());
                    // a definition read directly from the paths of a source and again through its parent counts
                    // once, with the parent; definitions are named uniquely like the applications of the tool
                    final int known = indexOf(result, defined.name());
                    if (defined.name().equals(nested.definition().name())) {
                        continue;
                    }
                    if (known >= 0) {
                        result.set(known, defined);
                        continue;
                    }
                    result.add(defined);
                    if (defined.kind() == DeliveryDefinition.Kind.AGGREGATE) {
                        open.add(new Nested(defined, nested.depth() + 1));
                    }
                }
            }
        }
        return result;
    }

    private static int indexOf(final List<DeliveryDefinition> definitions, final String name) {
        for (int index = 0; index < definitions.size(); index++) {
            if (definitions.get(index).name().equals(name)) {
                return index;
            }
        }
        return -1;
    }

    private Delivery delivery(final DeliveryDefinition definition, final DeliveryDefinition.Source chart,
            final Run run, final Set<String> usedValues, final Set<String> neighbours) {
        final String named = run.named.get(definition.name());
        final Environment environment = named != null
            ? new Environment(named, List.of(named), definition.namespace() == null ? named : definition.namespace(),
                definition.cluster())
            : run.settings.environments().environment(definition.namespace(), definition.name(), definition.cluster());
        run.environments.putIfAbsent(environment.id(), environment);
        final String namespace = definition.namespace() == null ? environment.namespace() : definition.namespace();
        final String reached = run.settings.reach(chart.repository());
        final FetchedState state = run.fetch(chart.repository(), chart.ref());
        final List<Delivery.ValuesSource> values = new ArrayList<>();
        final List<Path> valueFiles = new ArrayList<>();
        for (final DeliveryDefinition.ValuesReference reference : chart.values()) {
            final FetchedState valuesState = run.fetch(reference.repository(), reference.ref());
            final Path file = valuesState.available() ? valuesState.directory().resolve(reference.path()) : null;
            final boolean exists = file != null && Files.isRegularFile(file);
            values.add(new Delivery.ValuesSource(reference.repository(), reference.ref(), valuesState.commit(),
                reference.path(), exists));
            if (exists) {
                run.valueLines.computeIfAbsent(lineKey(reference.repository(), reference.ref(), reference.path()),
                    key -> sources.read(file).map(text -> text.lines().toList()).orElse(List.of()));
                valueFiles.add(file);
                usedValues.add(reference.repository() + "|" + reference.path());
                final String folder = reference.path().contains("/")
                    ? reference.path().substring(0, reference.path().lastIndexOf('/')) : "";
                sources.files(valuesState.directory(), folder.isEmpty() ? List.of() : List.of(folder)).stream()
                    .filter(other -> parent(other.path()).equals(folder))
                    .forEach(other -> neighbours.add(reference.repository() + "|" + other.path()));
            } else {
                run.findings.add(check.missing(definition, "the file of values " + reference.path() + " at "
                    + reference.ref() + " of " + reference.repository(), valuesState.message()));
            }
        }
        // Helm always applies the values of the chart itself, so they are never left over
        usedValues.add(chart.repository() + "|" + (chart.path().isEmpty() ? "" : chart.path() + "/") + "values.yaml");
        final Path chartFolder = state.available() ? state.directory().resolve(chart.path()) : null;
        final Optional<String> descriptor = chartFolder == null ? Optional.empty()
            : sources.read(chartFolder.resolve("Chart.yaml"));
        final Delivery.ChartSource source = new Delivery.ChartSource(chart.repository(), run.address(reached),
            chart.ref(), state.commit(), chart.path(), descriptor.map(text -> top(text, "name")).orElse(""),
            descriptor.map(text -> top(text, "version")).orElse(""),
            descriptor.map(text -> top(text, "appVersion")).orElse(""));
        final Delivery delivery = new Delivery(definition.name(), source, values, namespace, environment.id(),
            definition.releaseName(), null, Delivery.Rendering.NOT_IN_WORKSPACE, null, null);
        if (!state.available()) {
            run.findings.add(check.missing(definition, "the state " + chart.ref() + " of " + chart.repository(),
                state.message()));
            return delivery;
        }
        // without Chart.yaml a folder or a YAML file holds plain manifests, which the extension reads as they are
        final boolean plain = descriptor.isEmpty() && chartFolder != null && (Files.isDirectory(chartFolder)
            || Files.isRegularFile(chartFolder) && chartFolder.getFileName().toString().matches("(?i).+\\.ya?ml"));
        if (descriptor.isEmpty() && !plain) {
            run.findings.add(check.missing(definition, "the chart " + chart.path() + " at " + chart.ref() + " of "
                + chart.repository(), ""));
            return delivery;
        }
        final ChartRequest request = new ChartRequest(chartFolder, valueFiles, definition.releaseName(), namespace,
            run.settings.timeout(), run.settings.tool());
        RenderResult rendered = analysis.render(request);
        DependencyBuild fetched = null;
        if (!rendered.omitted().isEmpty() && run.settings.buildDependencies()) {
            // once per chart and state; the fetched charts stay in the copy for the further environments and runs
            fetched = run.dependencies.computeIfAbsent(chart.repository() + "|" + chart.ref() + "|" + chart.path(),
                key -> analysis.buildDependencies(chartFolder, DeploymentSettings.DEPENDENCY_TIMEOUT));
            if (fetched.successful()) {
                rendered = analysis.render(request);
            }
        }
        final String reason = fetched == null || fetched.successful()
            || fetched.outcome() == DependencyBuild.Outcome.NOT_AVAILABLE ? DEPENDENCY_HINT
            : "; fetching them failed (" + fetched.outcome().name().toLowerCase(Locale.ROOT)
                .replace('_', ' ') + (fetched.message().isEmpty() ? "" : ": " + fetched.message()) + ")"
                + DEPENDENCY_HINT;
        for (final RenderResult.Dependency dependency : rendered.omitted()) {
            // once per chart and state, not once per environment it is delivered to
            final String key = chart.repository() + "|" + chart.ref() + "|" + chart.path() + "|" + dependency.name();
            if (run.omitted.add(key)) {
                final String dependent = dependency.name() + (dependency.version().isEmpty() ? "" : " "
                    + dependency.version());
                // the subject names the chart first, so that the card of the chart in the tree carries the finding
                run.findings.add(SystemFinding.of(SystemFinding.Category.CHART_DEPENDENCY_MISSING, "",
                    chart.path() + " (" + dependent + ")", "The chart " + chart.path() + " at " + chart.ref()
                        + " of " + chart.repository() + " depends on the chart " + dependent
                        + (dependency.repository().isEmpty() ? "" : " from " + dependency.repository())
                        + ", which is not in its folder charts/; it is rendered without it" + reason));
            }
        }
        if (!rendered.successful()) {
            run.findings.add(SystemFinding.of(SystemFinding.Category.DEPLOYMENT_NOT_RENDERED, "", environment.id()
                + " " + definition.name() + " " + chart.path(), "The chart " + chart.path() + " of "
                    + definition.name() + " could not be rendered (" + rendered.failure().name().toLowerCase(
                        java.util.Locale.ROOT).replace('_', ' ') + ")" + (rendered.message().isBlank() ? ""
                            : ": " + rendered.message())));
            return delivery.rendered(Delivery.Rendering.NOT_RENDERED, rendered.message(), null);
        }
        final List<Resource> placed = rendered.resources().stream().map(resource -> resource.namespace()
            .isEmpty() ? new Resource(resource.kind(), resource.apiGroup(), resource.name(), namespace,
                resource.labels(), resource.references(), resource.template(), resource.concept(), null, 0,
                resource.manifest())
            : resource).toList();
        // the line of the template each resource comes from, for the links into the chart
        final Path templates = Files.isRegularFile(chartFolder) ? chartFolder.getParent() : chartFolder;
        // the lines of each template are kept as well, for the entries of the variables and configurations
        final List<Resource> resources = TemplateLines.locate(placed, template -> {
            final Optional<String> text = sources.read(templates.resolve(template));
            text.ifPresent(read -> run.valueLines.putIfAbsent(lineKey(source.repository(), source.ref(),
                source.file(template)), read.lines().toList()));
            return text;
        });
        return delivery.rendered(Delivery.Rendering.RENDERED, null, resources);
    }

    /** Reads the catalogue: the file in the folder of each application and the further files of the workspace. */
    private Catalog catalog(final Workspace workspace, final Run run) {
        final List<CatalogEntry> entries = new ArrayList<>();
        final Map<String, String> applications = new TreeMap<>();
        final Set<Path> read = new HashSet<>();
        for (final Application application : workspace.applications()) {
            final Path folder = application.project().directory() != null ? application.project().directory()
                : application.project().repository() != null ? workspace.checkouts().resolve(
                    application.project().repository().checkoutPath()) : null;
            if (folder == null) {
                continue;
            }
            final List<CatalogEntry> own = catalogFile(folder.resolve(CATALOG_FILE), read, 0, run);
            entries.addAll(own);
            own.stream().filter(entry -> entry.kind() == CatalogEntry.Kind.COMPONENT).findFirst()
                .ifPresent(entry -> applications.put(application.name(), entry.name()));
        }
        final Path directory = workspace.file().getParent();
        for (final String location : run.settings.catalogs()) {
            final int hash = location.indexOf('#');
            if (hash > 0 && location.indexOf(':', hash) > hash) {
                final String repository = location.substring(0, hash);
                final String ref = location.substring(hash + 1, location.indexOf(':', hash));
                final FetchedState state = run.fetch(repository, ref);
                if (state.available()) {
                    entries.addAll(catalogFile(state.directory().resolve(location.substring(location.indexOf(':',
                        hash) + 1)), read, 1, run));
                } else {
                    run.findings.add(SystemFinding.of(SystemFinding.Category.CATALOG_REFERENCE_MISSING, "",
                        location, "The catalogue " + location + " cannot be read: " + state.message()));
                }
            } else {
                entries.addAll(catalogFile(directory.resolve(location).normalize(), read, 1, run));
            }
        }
        for (final Application application : workspace.applications()) {
            if (!applications.containsKey(application.name()) && entries.stream().anyMatch(entry ->
                entry.kind() == CatalogEntry.Kind.COMPONENT && entry.name().equals(application.name()))) {
                applications.put(application.name(), application.name());
            }
        }
        final Map<String, CatalogEntry> unique = new LinkedHashMap<>();
        entries.forEach(entry -> unique.putIfAbsent(entry.kind() + "|" + entry.name(), entry));
        return new Catalog(new ArrayList<>(unique.values()), applications);
    }

    private List<CatalogEntry> catalogFile(final Path file, final Set<Path> read, final int depth, final Run run) {
        if (depth > DEEPEST_NESTING || !read.add(file)) {
            return List.of();
        }
        final Optional<String> text = sources.read(file);
        if (text.isEmpty()) {
            if (depth > 0) {
                run.findings.add(SystemFinding.of(SystemFinding.Category.CATALOG_REFERENCE_MISSING, "",
                    run.shown(file), "The catalogue file " + run.shown(file) + " does not exist"));
            }
            return List.of();
        }
        final List<CatalogEntry> result = new ArrayList<>();
        for (final CatalogEntry entry : catalogs.entries(run.shown(file), text.get())) {
            result.add(entry);
            if (entry.kind() == CatalogEntry.Kind.LOCATION) {
                for (final String target : entry.targets()) {
                    if (!target.contains("://")) {
                        result.addAll(catalogFile(file.getParent().resolve(target).normalize(), read, depth + 1,
                            run));
                    } else {
                        result.addAll(webCatalogFile(target, file, read, depth + 1, run));
                    }
                }
            }
        }
        return result;
    }

    /**
     * Reads a file of the catalogue that a location names by the address of its web view: the repository is fetched
     * at the named state, reached over the mappings of addresses of the deployment settings, as for the further
     * files of the workspace.
     */
    private List<CatalogEntry> webCatalogFile(final String url, final Path from, final Set<Path> read,
            final int depth, final Run run) {
        if (depth > DEEPEST_NESTING) {
            return List.of();
        }
        final Optional<SourceLinks.WebLocation> location = SourceLinks.parse(url);
        if (location.isEmpty()) {
            run.findings.add(SystemFinding.of(SystemFinding.Category.CATALOG_REFERENCE_MISSING, "", url,
                "The catalogue file " + url + " named in " + run.shown(from) + " cannot be read: the address is"
                    + " no file in the web view of GitHub, GitLab or Bitbucket Data Center; name the file of the"
                    + " repository under deployments.catalogs as <repository>#<ref>:<path>"));
            return List.of();
        }
        final String ref = location.get().ref() == null ? DeploymentDiscoveryService.CHECKED_OUT
            : location.get().ref();
        final FetchedState state = run.fetch(location.get().repository(), ref);
        if (!state.available()) {
            run.findings.add(SystemFinding.of(SystemFinding.Category.CATALOG_REFERENCE_MISSING, "", url,
                "The catalogue file " + url + " named in " + run.shown(from) + " cannot be read: " + state.message()
                    + "; map the address " + location.get().repository() + " under deployments.repositories to"
                    + " one that can be reached"));
            return List.of();
        }
        return catalogFile(state.directory().resolve(location.get().path()).normalize(), read, depth, run);
    }

    private static String top(final String text, final String key) {
        for (final String line : text.split("\\R")) {
            if (line.startsWith(key + ":")) {
                return line.substring(key.length() + 1).strip().replaceAll("^[\"']|[\"']$", "");
            }
        }
        return "";
    }

    private static String last(final String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static String parent(final String path) {
        return path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
    }

    /** A folder of further definitions still to read, with its depth. */
    private record Nested(DeliveryDefinition definition, int depth) {
    }

    /** The state of one gathering: settings, fetched copies, environments and findings. */
    private final class Run {

        private final DeploymentSettings settings;
        private final Path checkouts;
        private final boolean fetch;
        /** Folder of the workspace file, which the shown paths of local files are relative to. */
        private final Path base;
        private final Map<String, FetchedState> fetched = new HashMap<>();
        private final Map<String, Environment> environments = new LinkedHashMap<>();
        /** Environments named in the workspace file for charts without a definition, per definition. */
        private final Map<String, String> named = new LinkedHashMap<>();
        private final List<SystemFinding> findings = new ArrayList<>();
        private final Map<String, List<String>> valueLines = new HashMap<>();
        /** Dependencies of charts already reported as missing, per chart, state and dependency. */
        private final Set<String> omitted = new HashSet<>();
        private final Map<String, DependencyBuild> dependencies = new HashMap<>();

        Run(final DeploymentSettings settings, final Path checkouts, final boolean fetch, final Path base) {
            this.settings = settings;
            this.checkouts = checkouts;
            this.fetch = fetch;
            this.base = base;
        }

        /**
         * The path of a file as pages and findings show it: inside the copies of the repositories relative to
         * them, otherwise relative to the folder of the workspace file, so that no local folder shows.
         */
        String shown(final Path file) {
            final Path absolute = file.toAbsolutePath().normalize();
            final Path copies = checkouts == null ? null : checkouts.toAbsolutePath().normalize();
            final Path relative = copies != null && absolute.startsWith(copies) ? copies.relativize(absolute)
                : base != null && absolute.getRoot() != null && absolute.getRoot().equals(base.getRoot())
                    ? base.normalize().relativize(absolute) : absolute;
            return relative.toString().replace('\\', '/');
        }

        /**
         * An address as pages and findings show it: a local folder like a file, see {@link #shown(Path)}; an address
         * with a scheme as it is.
         */
        String address(final String address) {
            final boolean folder = !address.contains("://") && !address.startsWith("git@")
                && (address.matches("^[A-Za-z]:[\\\\/].*") || address.startsWith("/"));
            return folder ? shown(Path.of(address)) : address;
        }

        /** Fetches a state once per run, over the mapping of addresses. */
        FetchedState fetch(final String repository, final String ref) {
            return fetched.computeIfAbsent(repository + "|" + ref, key -> {
                final String reached = settings.reach(repository);
                final FetchedState state = sources.fetch(reached, ref, checkouts, fetch, settings.timeout());
                // a problem names the address of the workspace file, not the one it is reached at, which may be a
                // local folder
                return state.available() || state.message() == null || reached.equals(repository) ? state
                    : FetchedState.missing(state.repository(), ref, state.status(), state.message().replace(reached,
                        repository));
            });
        }
    }
}
