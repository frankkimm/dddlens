package de.kimmlingen.dddlens.application.wizard.service;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.analysis.service.ContractDiscoveryService;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentDiscoveryService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.frontend.port.out.FrontendFolderPort;
import de.kimmlingen.dddlens.application.recording.port.out.RecordingPort;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.application.wizard.model.NewApplication;
import de.kimmlingen.dddlens.application.wizard.model.NewFrontend;
import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.out.ProjectFolderPort;
import de.kimmlingen.dddlens.application.wizard.port.out.RemoteRepositoryPort;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.out.BuildPort;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectStructurePort;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspacePort;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.frontend.FrontendDetection;
import de.kimmlingen.dddlens.domain.wizard.ConfigPlace;
import de.kimmlingen.dddlens.domain.wizard.ProjectDraft;
import de.kimmlingen.dddlens.domain.wizard.ProjectFacts;
import de.kimmlingen.dddlens.domain.wizard.SourceKind;
import de.kimmlingen.dddlens.domain.wizard.WizardPolicy;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The wizard that builds a workspace: looks at project folders and Git URLs without changing them, proposes the
 * values per project, tries build commands, writes the workspace file completely or not at all, and lets the analysis
 * write a first configuration per project.
 */
public class WizardService {

    /** Name of the workspace file the wizard writes into the documentation folder. */
    public static final String WORKSPACE_FILE = "dddlens-workspace.yaml";

    private static final Duration TRY_BUILD = Duration.ofMinutes(10);

    private static final Pattern REMOTE = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]*://|[^/@:\\s]+@[^:/\\s]+:).+");

    private static final Pattern FULL_COMMIT = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");

    private final ProjectFolderPort folders;
    private final ProjectStructurePort structures;
    private final RemoteRepositoryPort remotes;
    private final BuildPort builds;
    private final WorkspacePort workspaces;
    private final WorkspaceEditPort workspaceFiles;
    private final WorkspaceRepositoryPort repositories;
    private final RecordingPort recording;
    private final ConfigurationEditPort configurations;
    private final WorkspaceSnapshotService snapshots;
    private final WorkspacePreparationService preparation;
    private final AnalysisService analysis;
    private final FrontendFolderPort frontendFolders;
    private final ContractDiscoveryService contracts;
    private final DeploymentDiscoveryService deployments;
    private final WizardPolicy policy = new WizardPolicy();
    private final FrontendDetection detection = new FrontendDetection();
    /** Configurations this wizard wrote, which a new analysis with another profile may replace. */
    private final Set<Path> written = ConcurrentHashMap.newKeySet();

    /**
     * Creates the service.
     *
     * @param folders        looking at folders
     * @param structures     reading Maven projects
     * @param remotes        asking Git repositories for their states
     * @param builds         running build commands
     * @param workspaces     reading workspace files
     * @param workspaceFiles writing workspace files
     * @param repositories   finding the repository of a folder
     * @param recording      creating a repository
     * @param configurations replacing a configuration the wizard wrote
     * @param snapshots      opening the workspace
     * @param preparation    fetching and building an application
     * @param analysis       the analysis that writes the first configuration
     */
    public WizardService(final ProjectFolderPort folders, final ProjectStructurePort structures,
            final RemoteRepositoryPort remotes, final BuildPort builds, final WorkspacePort workspaces,
            final WorkspaceEditPort workspaceFiles, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording, final ConfigurationEditPort configurations,
            final WorkspaceSnapshotService snapshots, final WorkspacePreparationService preparation,
            final AnalysisService analysis) {
        this(folders, structures, remotes, builds, workspaces, workspaceFiles, repositories, recording,
            configurations, snapshots, preparation, analysis, null);
    }

    /**
     * Creates the service that also proposes frontends.
     *
     * @param folders         looking at folders
     * @param structures      reading Maven projects
     * @param remotes         asking Git repositories for their states
     * @param builds          running build commands
     * @param workspaces      reading workspace files
     * @param workspaceFiles  writing workspace files
     * @param repositories    finding the repository of a folder
     * @param recording       creating a repository
     * @param configurations  replacing a configuration the wizard wrote
     * @param snapshots       opening the workspace
     * @param preparation     fetching and building an application
     * @param analysis        the analysis that writes the first configuration
     * @param frontendFolders looking at frontends and the ports of backends; {@code null} for none
     */
    public WizardService(final ProjectFolderPort folders, final ProjectStructurePort structures,
            final RemoteRepositoryPort remotes, final BuildPort builds, final WorkspacePort workspaces,
            final WorkspaceEditPort workspaceFiles, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording, final ConfigurationEditPort configurations,
            final WorkspaceSnapshotService snapshots, final WorkspacePreparationService preparation,
            final AnalysisService analysis, final FrontendFolderPort frontendFolders) {
        this(folders, structures, remotes, builds, workspaces, workspaceFiles, repositories, recording,
            configurations, snapshots, preparation, analysis, frontendFolders, null);
    }

    /**
     * Creates the service that also proposes frontends and adds the AsyncAPI descriptions found in the project and
     * the dependencies of an application to its entry when it analyses it the first time.
     *
     * @param folders         looking at folders
     * @param structures      reading Maven projects
     * @param remotes         asking Git repositories for their states
     * @param builds          running build commands
     * @param workspaces      reading workspace files
     * @param workspaceFiles  writing workspace files
     * @param repositories    finding the repository of a folder
     * @param recording       creating a repository
     * @param configurations  replacing a configuration the wizard wrote
     * @param snapshots       opening the workspace
     * @param preparation     fetching and building an application
     * @param analysis        the analysis that writes the first configuration
     * @param frontendFolders looking at frontends and the ports of backends; {@code null} for none
     * @param contracts       finding AsyncAPI descriptions; {@code null} for none
     */
    public WizardService(final ProjectFolderPort folders, final ProjectStructurePort structures,
            final RemoteRepositoryPort remotes, final BuildPort builds, final WorkspacePort workspaces,
            final WorkspaceEditPort workspaceFiles, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording, final ConfigurationEditPort configurations,
            final WorkspaceSnapshotService snapshots, final WorkspacePreparationService preparation,
            final AnalysisService analysis, final FrontendFolderPort frontendFolders,
            final ContractDiscoveryService contracts) {
        this(folders, structures, remotes, builds, workspaces, workspaceFiles, repositories, recording,
            configurations, snapshots, preparation, analysis, frontendFolders, contracts, null);
    }

    /**
     * Creates the service that also proposes frontends, the AsyncAPI descriptions of an application and the
     * sources of deliveries found in the projects.
     *
     * @param folders         looking at folders
     * @param structures      reading Maven projects
     * @param remotes         asking Git repositories for their states
     * @param builds          running build commands
     * @param workspaces      reading workspace files
     * @param workspaceFiles  writing workspace files
     * @param repositories    finding the repository of a folder
     * @param recording       creating a repository
     * @param configurations  replacing a configuration the wizard wrote
     * @param snapshots       opening the workspace
     * @param preparation     fetching and building an application
     * @param analysis        the analysis that writes the first configuration
     * @param frontendFolders looking at frontends and the ports of backends; {@code null} for none
     * @param contracts       finding AsyncAPI descriptions; {@code null} for none
     * @param deployments     finding definitions of deliveries and charts; {@code null} for none
     */
    public WizardService(final ProjectFolderPort folders, final ProjectStructurePort structures,
            final RemoteRepositoryPort remotes, final BuildPort builds, final WorkspacePort workspaces,
            final WorkspaceEditPort workspaceFiles, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording, final ConfigurationEditPort configurations,
            final WorkspaceSnapshotService snapshots, final WorkspacePreparationService preparation,
            final AnalysisService analysis, final FrontendFolderPort frontendFolders,
            final ContractDiscoveryService contracts, final DeploymentDiscoveryService deployments) {
        this.deployments = deployments;
        this.frontendFolders = frontendFolders;
        this.contracts = contracts;
        this.folders = Objects.requireNonNull(folders, "folders");
        this.structures = Objects.requireNonNull(structures, "structures");
        this.remotes = Objects.requireNonNull(remotes, "remotes");
        this.builds = Objects.requireNonNull(builds, "builds");
        this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
        this.workspaceFiles = Objects.requireNonNull(workspaceFiles, "workspaceFiles");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
        this.recording = Objects.requireNonNull(recording, "recording");
        this.configurations = Objects.requireNonNull(configurations, "configurations");
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
    }

    /**
     * Looks at the documentation folder and the projects; changes nothing.
     *
     * @param sources the folder and the projects
     * @return what was found, with a proposal per usable project
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the folder is not a valid path
     */
    public Wizard.Inspection inspect(final Wizard.Sources sources) {
        final Path documentation = path(sources.documentation(), "documentation folder");
        final ProjectFolderPort.Folder folder = folders.inspect(documentation);
        final Path file = documentation.resolve(WORKSPACE_FILE);
        final boolean existing = Files.isRegularFile(file);
        final List<String> taken = existing ? names(workspaces.load(file)) : List.of();
        final Set<String> used = lower(taken);
        final List<Wizard.Found> found = new ArrayList<>();
        for (final String location : sources.locations()) {
            final ProjectFacts facts = facts(location);
            final ProjectDraft draft = policy.propose(facts, used);
            if (draft != null) {
                used.add(draft.name().toLowerCase(Locale.ROOT));
            }
            found.add(new Wizard.Found(facts.location(), facts.remote(), facts.reachable(), facts.problem(),
                facts.maven(), facts.modules().stream().map(module -> new Wizard.Module(module.coordinate(),
                    module.sources(), module.packaging())).toList(), facts.configFile(),
                policy.kinds(facts).stream().map(kind -> new Wizard.Kind(kind.name(), kind.reliability().name(),
                    kind.builds())).toList(), draft == null ? null : project(draft), null));
        }
        final List<Wizard.Found> withFrontends = deployments(documentation, frontends(found));
        final String repository = folder.exists() ? repositories.locate(documentation).map(Path::toString)
            .orElse(null) : null;
        return new Wizard.Inspection(documentation.toString(), folder.exists(),
            folder.exists() ? folder.writable() : writableParent(documentation), repository, file.toString(),
            existing, taken, withFrontends);
    }

    /**
     * Proposes the frontends among the found folders: a folder without Maven or Gradle modules that holds a frontend
     * gets the entry the detection proposes, with the prefixes given to the found applications by their HTTP ports.
     */
    /** Whether a found folder is a Java project: a Maven project, or a build whose modules could be read. */
    private static boolean backend(final Wizard.Found project) {
        return project.maven() || !project.modules().isEmpty();
    }

    private List<Wizard.Found> frontends(final List<Wizard.Found> found) {
        if (frontendFolders == null) {
            return found;
        }
        final Map<String, Integer> ports = new LinkedHashMap<>();
        for (final Wizard.Found project : found) {
            if (backend(project) && !project.remote() && project.proposal() != null) {
                frontendFolders.httpPort(Path.of(project.location()))
                    .ifPresent(port -> ports.put(project.proposal().name(), port));
            }
        }
        final List<Wizard.Found> result = new ArrayList<>();
        for (final Wizard.Found project : found) {
            if (backend(project) || project.remote() || !project.reachable()) {
                result.add(project);
                continue;
            }
            final Path directory = Path.of(project.location());
            final Wizard.FrontendEntry entry = frontendFolders.frontend(directory)
                .map(folder -> detection.propose(folder, ports))
                .map(proposal -> new Wizard.FrontendEntry(project.location(), directory.getFileName().toString(),
                    proposal.framework(), proposal.apis(), proposal.prefixes().stream().map(prefix ->
                        new Wizard.Prefix(prefix.prefix(), prefix.application(), prefix.rewrite(), prefix.target()))
                        .toList()))
                .orElse(null);
            result.add(entry == null ? project : new Wizard.Found(project.location(), project.remote(),
                project.reachable(), project.problem(), project.maven(), project.modules(), project.configFile(),
                project.kinds(), project.proposal(), entry));
        }
        return result;
    }

    /**
     * Proposes the sources of deliveries among the found local folders: the folders with Argo CD definitions, or
     * else the Helm charts, read at the state the folder has checked out.
     */
    private List<Wizard.Found> deployments(final Path documentation, final List<Wizard.Found> found) {
        if (deployments == null) {
            return found;
        }
        final List<Wizard.Found> result = new ArrayList<>();
        for (final Wizard.Found project : found) {
            if (project.remote() || !project.reachable()) {
                result.add(project);
                continue;
            }
            final Path directory = Path.of(project.location()).toAbsolutePath().normalize();
            final String relative = documentation.toAbsolutePath().normalize().relativize(directory).toString()
                .replace('\\', '/');
            final Wizard.DeploymentEntry entry = deployments.propose(relative.isEmpty() ? "." : relative,
                DeploymentDiscoveryService.CHECKED_OUT, directory).map(source -> new Wizard.DeploymentEntry(
                    project.location(), source.repository(), source.ref(), source.paths(), source.charts().stream()
                        .map(chart -> new Wizard.ChartEntry(chart.path(), chart.environments().stream().map(
                            environment -> new Wizard.EnvironmentEntry(environment.name(), environment.values()))
                            .toList())).toList())).orElse(null);
            result.add(entry == null ? project : new Wizard.Found(project.location(), project.remote(),
                project.reachable(), project.problem(), project.maven(), project.modules(), project.configFile(),
                project.kinds(), project.proposal(), project.frontend(), entry));
        }
        return result;
    }

    /** The confirmed sources of deliveries as the workspace file names them. */
    private static List<DeploymentSettings.Source> sources(final List<Wizard.DeploymentEntry> entries) {
        return entries.stream().map(entry -> new DeploymentSettings.Source(entry.repository(), entry.ref(),
            entry.paths(), entry.charts().stream().map(chart -> new DeploymentSettings.ChartSetting(chart.path(),
                chart.environments().stream().map(environment -> new DeploymentSettings.ChartEnvironment(
                    environment.name(), null, environment.values())).toList())).toList())).toList();
    }

    /**
     * Tries a build command in a project folder; the result shows whether it works before anything is saved.
     *
     * @param directory the project folder
     * @param command   the command
     * @return how it ended with its last lines
     */
    public Wizard.BuildTest testBuild(final String directory, final String command) {
        final Path folder = path(directory, "project folder");
        if (command == null || command.isBlank()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The build command is empty.");
        }
        final Path log = folder.resolve("target").resolve("dddlens-wizard-build.log");
        final LinkedList<String> tail = new LinkedList<>();
        final BuildRun run = builds.run(new Build(folder, command.strip(), TRY_BUILD), TRY_BUILD, log, line -> {
            synchronized (tail) {
                tail.add(line);
                if (tail.size() > BuildRun.TAIL_LINES) {
                    tail.removeFirst();
                }
            }
        });
        return new Wizard.BuildTest(run.successful(), run.exitCode(), run.timedOut(), run.duration().toSeconds(),
            run.tail().isEmpty() ? List.copyOf(tail) : run.tail());
    }

    /**
     * Writes the confirmed projects into the workspace file of the documentation folder: a new file, or added to the
     * existing one with its comments, replacing applications the user corrects. Nothing is written if a project has
     * a problem; no project folder is touched.
     *
     * @param save the projects and whether to create a repository
     * @return the file and the added applications, or the problems
     */
    public Wizard.Saved save(final Wizard.Save save) {
        final Path documentation = path(save.documentation(), "documentation folder");
        final Path file = documentation.resolve(WORKSPACE_FILE);
        final boolean existing = Files.isRegularFile(file);
        final Workspace workspace = existing ? workspaces.load(file) : null;
        final List<String> present = workspace == null ? List.of() : names(workspace);
        if (!present.containsAll(save.replace())) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "The workspace has no application "
                + save.replace().stream().filter(name -> !present.contains(name)).toList());
        }
        // names of corrected projects are free again
        final Set<String> taken = lower(present.stream().filter(name -> !save.replace().contains(name)).toList());
        final List<ProjectDraft> drafts = save.projects().stream().map(WizardService::draft).toList();
        final List<Wizard.Problem> problems = new ArrayList<>();
        final Set<String> twice = policy.duplicates(drafts);
        final List<NewApplication> applications = new ArrayList<>();
        for (final ProjectDraft draft : drafts) {
            final ProjectFacts facts = facts(draft.location());
            policy.check(draft, facts, taken).forEach(problem -> problems.add(new Wizard.Problem(draft.location(),
                problem.field(), problem.code())));
            if (draft.name() != null && twice.contains(draft.name().toLowerCase(Locale.ROOT))) {
                problems.add(new Wizard.Problem(draft.location(), "name", WizardPolicy.Problem.NAME_TAKEN));
            }
            if (problems.isEmpty()) {
                try {
                    applications.add(application(draft, documentation, workspace));
                } catch (final DddlensException unknown) {
                    problems.add(new Wizard.Problem(draft.location(), "version", unknown.code()));
                }
            }
        }
        if (drafts.isEmpty()) {
            problems.add(new Wizard.Problem("", "projects", "NO_PROJECT"));
        }
        if (!problems.isEmpty()) {
            return new Wizard.Saved(null, List.of(), problems, false);
        }
        if (existing) {
            final EditableText current = workspaceFiles.read(file);
            workspaceFiles.write(file, current.fingerprint(), workspaceFiles.withDeployments(file,
                workspaceFiles.withFrontends(file, workspaceFiles.withApplications(current, applications,
                    save.replace()), newFrontends(documentation, save.frontends())), sources(save.deployments())));
        } else {
            workspaceFiles.create(file, workspaceFiles.withDeployments(file, workspaceFiles.withFrontends(file,
                workspaceFiles.newWorkspace(file, applications), newFrontends(documentation, save.frontends())),
                sources(save.deployments())));
        }
        boolean created = false;
        if (save.createRepository() && repositories.locate(documentation).isEmpty()) {
            recording.init(documentation);
            created = true;
        }
        snapshots.open(file);
        return new Wizard.Saved(file.toString(), applications.stream().map(NewApplication::name).toList(),
            List.of(), created);
    }

    /**
     * Fetches or builds an application of the open workspace, analyses it without configuration and lets the
     * analysis write its first configuration. With another profile it replaces a configuration this wizard wrote;
     * one the user had is never replaced.
     *
     * @param application name of the application
     * @param profile     the profile to use; {@code null} lets the analysis choose
     * @return the result, also when fetching, building or analysing failed
     */
    public Wizard.Analysis generate(final String application, final String profile) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final Application app = snapshot.application(application).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown application " + application)).application();
        final Path configFile = app.configFile();
        final Path directory = app.output().directory().resolve("analysis");
        try (Preparation prepared = preparation.prepare(app, snapshot.workspace().checkouts(),
                new RunOptions(false, false, null, null), WorkspacePreparationService.PreparationProgress.NONE)) {
            if (prepared.failed()) {
                return failed(application, prepared.failure().stage().name(), prepared.failure().message(),
                    prepared.failure().logTail(), configFile);
            }
            addContracts(snapshot.workspace(), app, prepared.input().classpath());
            final boolean replace = configFile != null && written.contains(configFile) && Files.exists(configFile);
            final AnalysisService.Analysis result = analysis.analyze(prepared.input(), configFile, directory,
                new AnalysisOptions(profile, app.basePackage(), null));
            if (result.configurationWritten() != null) {
                written.add(result.configurationWritten());
            } else if (replace && result.proposalFile() != null) {
                final EditableText current = configurations.read(configFile);
                configurations.write(configFile, current.fingerprint(),
                    Files.readString(result.proposalFile()));
            }
            final ConfigurationProposal proposal = result.outcome().proposal();
            return new Wizard.Analysis(application, true, null, null, List.of(), proposal.selectedProfile(),
                proposal.profileForced(), proposal.assessments().stream()
                    .map(assessment -> new Wizard.Assessment(assessment.profile(), assessment.coverage())).toList(),
                proposal.scopeTypeCount(), proposal.open().size(), String.valueOf(configFile),
                result.report() == null ? null : result.report().toString());
        } catch (final DddlensException | IOException e) {
            return failed(application, "ANALYSIS", e.getMessage(), List.of(), configFile);
        }
    }

    /**
     * Adds the AsyncAPI descriptions found in the project and the dependencies of an application to its entry in
     * the workspace file, unless the file lists them already, and opens the workspace again.
     */
    private void addContracts(final Workspace workspace, final Application application,
            final List<Path> classpath) {
        if (contracts == null) {
            return;
        }
        final List<ApiSource> found = contracts.propose(workspace, application.name(),
            workspace.projectDirectory(application).orElse(null), classpath);
        if (found.isEmpty()) {
            return;
        }
        final EditableText current = workspaceFiles.read(workspace.file());
        final String changed = workspaceFiles.withApis(current, application.name(), found);
        if (!changed.equals(current.text())) {
            workspaceFiles.write(workspace.file(), current.fingerprint(), changed);
            snapshots.open(workspace.file());
        }
    }

    private static Wizard.Analysis failed(final String application, final String stage, final String message,
            final List<String> tail, final Path configFile) {
        return new Wizard.Analysis(application, false, stage, message, tail == null ? List.of() : tail, null, false,
            List.of(), 0, 0, String.valueOf(configFile), null);
    }

    /** What the wizard can find out about a folder or a Git URL without changing it. */
    private ProjectFacts facts(final String location) {
        final String given = location == null ? "" : location.strip();
        if (REMOTE.matcher(given).matches()) {
            final Optional<String> head = remotes.head(given);
            // the files of a repository are only known after fetching, so both ways are offered
            return new ProjectFacts(given, true, head.isPresent(), true, false, null, null, List.of(), null,
                head.orElse(null), head.isPresent() ? null : "UNREACHABLE");
        }
        final Path directory;
        try {
            directory = Path.of(given).toAbsolutePath().normalize();
        } catch (final InvalidPathException e) {
            return new ProjectFacts(given.isEmpty() ? "?" : given, false, false, false, false, null, null, null,
                null, null, "INVALID_PATH");
        }
        final ProjectFolderPort.Folder folder = folders.inspect(directory);
        if (!folder.exists() || !folder.readable()) {
            return new ProjectFacts(directory.toString(), false, false, false, false, null, null, null, null, null,
                folder.exists() ? "NOT_READABLE" : "NOT_FOUND");
        }
        if (!folder.maven() && !folder.gradle()) {
            return new ProjectFacts(directory.toString(), false, true, false, false, null, null, List.of(),
                folder.configFile(), null, null);
        }
        try {
            final ProjectStructure structure = structures.read(directory, RepositorySettings.DEFAULT);
            final ProjectModule root = structure.modules().stream()
                .filter(module -> module.directory().toAbsolutePath().normalize().equals(directory)).findFirst()
                .orElse(structure.modules().isEmpty() ? null : structure.modules().getFirst());
            final List<ProjectFacts.Module> modules = structure.modules().stream()
                .map(module -> new ProjectFacts.Module(module.coordinate().groupId() + ":"
                    + module.coordinate().artifactId(), !module.sourceRoots().isEmpty(), module.packaging()))
                .toList();
            final boolean classes = structure.modules().stream().filter(module -> !module.sourceRoots().isEmpty())
                .allMatch(module -> module.outputDirectory() != null && folders.hasClasses(module.outputDirectory()));
            return new ProjectFacts(directory.toString(), false, true, folder.maven(), classes && !modules.isEmpty(),
                root == null ? null : root.coordinate().artifactId(), root == null ? null : root.coordinate().version(),
                modules, folder.configFile(), null, null);
        } catch (final DddlensException e) {
            // a project that cannot be read as a build can still be read as source text
            return new ProjectFacts(directory.toString(), false, true, false, false, null, null, List.of(),
                folder.configFile(), null, null);
        }
    }

    private NewApplication application(final ProjectDraft draft, final Path documentation,
            final Workspace workspace) {
        final String config = draft.configPlace() == ConfigPlace.PROJECT
            ? relative(documentation, Path.of(draft.location()).resolve(draft.configFile()))
            : draft.name() + ".yaml";
        final String output = "out/" + draft.name();
        if (draft.kind().remote()) {
            final RemoteRepositoryPort.State state = state(draft.location(), draft.version());
            String buildDirectory = null;
            if (draft.kind().builds()) {
                final RepositorySource source = new RepositorySource(draft.location(), state.commit(), state.tag());
                final Path checkouts = workspace != null ? workspace.checkouts()
                    : documentation.resolve(Workspace.DEFAULT_CHECKOUTS);
                buildDirectory = relative(documentation, checkouts.resolve(source.checkoutPath()));
            }
            return new NewApplication(draft.name(), null, null, draft.location(), state.commit(), state.tag(),
                draft.kind().source(), config, output, draft.analysed(), draft.classpath(), buildDirectory,
                draft.kind().builds() ? draft.buildCommand() : null);
        }
        final String directory = relative(documentation, Path.of(draft.location()));
        return new NewApplication(draft.name(), draft.version(), directory, null, null, null, draft.kind().source(),
            config, output, draft.analysed(), draft.classpath(), draft.kind().builds() ? directory : null,
            draft.kind().builds() ? draft.buildCommand() : null);
    }

    private RemoteRepositoryPort.State state(final String url, final String ref) {
        if (ref != null && FULL_COMMIT.matcher(ref.toLowerCase(Locale.ROOT)).matches()) {
            return new RemoteRepositoryPort.State(ref.toLowerCase(Locale.ROOT), null);
        }
        return remotes.resolve(url, ref).orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT,
            "The repository " + url + " has no branch, tag or commit " + ref + "."));
    }

    private static ProjectDraft draft(final Wizard.Project project) {
        final SourceKind kind;
        try {
            kind = SourceKind.valueOf(project.kind());
        } catch (final IllegalArgumentException | NullPointerException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown way " + project.kind(), e);
        }
        final ConfigPlace place = "PROJECT".equals(project.configPlace()) ? ConfigPlace.PROJECT
            : ConfigPlace.DOCUMENTATION;
        return new ProjectDraft(project.location(), kind, project.name(), project.version(), project.buildCommand(),
            project.analysed(), project.classpath(), place, project.configFile());
    }

    private static Wizard.Project project(final ProjectDraft draft) {
        return new Wizard.Project(draft.location(), draft.kind().name(), draft.name(), draft.version(),
            draft.buildCommand(), draft.analysed(), draft.classpath(), draft.configPlace().name(),
            draft.configFile());
    }

    private static List<String> names(final Workspace workspace) {
        return workspace.applications().stream().map(Application::name).toList();
    }

    private static Set<String> lower(final List<String> names) {
        final Set<String> lower = new HashSet<>();
        names.forEach(name -> lower.add(name.toLowerCase(Locale.ROOT)));
        return lower;
    }

    private static boolean writableParent(final Path directory) {
        Path parent = directory.getParent();
        while (parent != null && !Files.exists(parent)) {
            parent = parent.getParent();
        }
        return parent != null && Files.isWritable(parent);
    }

    private static Path path(final String text, final String what) {
        if (text == null || text.isBlank()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The " + what + " is missing.");
        }
        try {
            return Path.of(text.strip()).toAbsolutePath().normalize();
        } catch (final InvalidPathException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Not a valid " + what + ": " + text, e);
        }
    }

    /** The confirmed frontends with their folders and descriptions relative to the documentation folder. */
    private static List<NewFrontend> newFrontends(final Path documentation, final List<Wizard.FrontendEntry> entries) {
        final List<NewFrontend> frontends = new ArrayList<>();
        for (final Wizard.FrontendEntry entry : entries) {
            final Path directory = path(entry.location(), "folder of the frontend");
            frontends.add(new NewFrontend(entry.name(), relative(documentation, directory), entry.apis().stream()
                .map(api -> relative(documentation, directory.resolve(api))).toList(), entry.prefixes()));
        }
        return frontends;
    }

    private static String relative(final Path base, final Path path) {
        final Path absolute = path.toAbsolutePath().normalize();
        if (absolute.getRoot() != null && !absolute.getRoot().equals(base.getRoot())) {
            return absolute.toString().replace('\\', '/');
        }
        final String relative = base.relativize(absolute).toString().replace('\\', '/');
        return relative.isEmpty() ? "." : relative;
    }
}
