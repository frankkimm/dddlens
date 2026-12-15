package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessModelSource;
import de.kimmlingen.dddlens.application.rolemodel.model.RepositoryOrigin;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.BuildPort;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectRevisionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RepositoryCheckoutPort;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspacePort;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.FixedState;
import de.kimmlingen.dddlens.domain.workspace.ProcessSource;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceViolation;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Prepares the applications of a workspace for an analysis: loads and checks the workspace file, builds an
 * application and resolves its artifacts. Every flow over a workspace uses it, so that build and resolution behave
 * alike whether diagrams are drawn or a configuration is proposed.
 */
public class WorkspacePreparationService {

    /** File name of the build log in the output directory of an application. */
    public static final String BUILD_LOG = "build.log";

    private final WorkspacePort workspacePort;
    private final BuildPort buildPort;
    private final ArtifactResolutionPort resolutionPort;
    private final ProjectInputService projectInput;
    private final RepositoryCheckoutPort checkoutPort;
    private final ProjectRevisionPort revisionPort;

    /**
     * Creates the service for workspaces whose applications name artifacts only.
     *
     * @param workspacePort  reader of the workspace file
     * @param buildPort      build before the analysis
     * @param resolutionPort resolution of artifacts
     */
    public WorkspacePreparationService(final WorkspacePort workspacePort, final BuildPort buildPort,
            final ArtifactResolutionPort resolutionPort) {
        this(workspacePort, buildPort, resolutionPort, null, null);
    }

    /**
     * Creates the service.
     *
     * @param workspacePort  reader of the workspace file
     * @param buildPort      build before the analysis
     * @param resolutionPort resolution of artifacts
     * @param projectInput   input from a project directory, or {@code null} if projects are not supported
     * @param checkoutPort   fetching of repositories, or {@code null} if repositories are not supported
     */
    public WorkspacePreparationService(final WorkspacePort workspacePort, final BuildPort buildPort,
            final ArtifactResolutionPort resolutionPort, final ProjectInputService projectInput,
            final RepositoryCheckoutPort checkoutPort) {
        this(workspacePort, buildPort, resolutionPort, projectInput, checkoutPort, null);
    }

    /**
     * Creates the service that also records the commit of a project in its outputs.
     *
     * @param workspacePort  reader of the workspace file
     * @param buildPort      build before the analysis
     * @param resolutionPort resolution of artifacts
     * @param projectInput   input from a project directory, or {@code null} if projects are not supported
     * @param checkoutPort   fetching of repositories, or {@code null} if repositories are not supported
     * @param revisionPort   commit of a project folder, or {@code null} if it is not recorded
     */
    public WorkspacePreparationService(final WorkspacePort workspacePort, final BuildPort buildPort,
            final ArtifactResolutionPort resolutionPort, final ProjectInputService projectInput,
            final RepositoryCheckoutPort checkoutPort, final ProjectRevisionPort revisionPort) {
        this.workspacePort = Objects.requireNonNull(workspacePort, "workspacePort");
        this.buildPort = Objects.requireNonNull(buildPort, "buildPort");
        this.resolutionPort = Objects.requireNonNull(resolutionPort, "resolutionPort");
        this.projectInput = projectInput;
        this.checkoutPort = checkoutPort;
        this.revisionPort = revisionPort;
    }

    /**
     * Loads and checks a workspace file.
     *
     * @param workspaceFile the workspace file
     * @return the workspace with all applications
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the file breaks a rule
     */
    public Workspace load(final Path workspaceFile) {
        final Workspace workspace = workspacePort.load(workspaceFile);
        final var violations = workspace.validate();
        if (!violations.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Invalid workspace "
                + workspace.file() + ": " + violations.stream().map(WorkspaceViolation::toString)
                    .collect(Collectors.joining("; ")));
        }
        return workspace;
    }

    /**
     * Restricts a workspace to the named applications.
     *
     * @param workspace    the workspace
     * @param applications names of the applications, empty for all
     * @return the selected workspace
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} for an unknown name
     */
    public Workspace select(final Workspace workspace, final Set<String> applications) {
        try {
            return workspace.select(applications);
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, e.getMessage(), e);
        }
    }

    /**
     * Builds an application, unless builds are switched off, and resolves its artifacts. A failure stays with the
     * application and is returned, not thrown.
     *
     * @param application the application
     * @param options     options of the run
     * @param progress    receiver of progress messages
     * @return the analysis input, or the failure with the build that ran
     */
    public Preparation prepare(final Application application, final RunOptions options,
            final PreparationProgress progress) {
        return prepare(application, null, options, progress);
    }

    /**
     * Fetches the repository of an application if it names one, builds it unless builds are switched off or the
     * sources are requested, and turns its artifacts or its project into the input of an analysis. A failure stays
     * with the application and is returned, not thrown.
     *
     * @param application the application
     * @param checkouts   folder for fetched repositories of the workspace; the options may override it
     * @param options     options of the run
     * @param progress    receiver of progress messages
     * @return the analysis input, or the failure with the build that ran
     */
    public Preparation prepare(final Application application, final Path checkouts, final RunOptions options,
            final PreparationProgress progress) {
        final Path output = application.output().directory();
        final String name = application.name();
        final SourceSelection selection = options.source() != null ? options.source()
            : application.project().selection();
        final Path copies = options.checkouts() != null ? options.checkouts() : checkouts;
        final FixedState fixed = application.project().fixed();
        if (fixed != null && !options.current() && !atFixedState(application.project().directory(), fixed)) {
            // the fixed state runs in a copy of its own; the project directory stays as it is
            progress.fetching(name);
            final CheckedOutRepository state;
            try {
                state = checkout(RepositorySource.state(application.project().directory(), fixed.commit(),
                    fixed.tag()), copies, true, options.defaultBuildTimeout());
            } catch (final RuntimeException e) {
                return Preparation.failed(failure(FailureStage.FETCH, e), null);
            }
            return withOrigin(prepare(application.inCopy(application.project().directory(), state.directory(),
                application.output()), checkouts, options, progress), application.project().directory());
        }
        CheckedOutRepository repository = null;
        if (application.project().repository() != null) {
            progress.fetching(name);
            try {
                if (checkoutPort == null || copies == null) {
                    throw new DddlensException(DddlensException.FETCH_FAILED,
                        "repositories cannot be fetched in this run");
                }
                repository = checkoutPort.checkout(application.project().repository(), copies, options.fetch(),
                    application.hasBuild() ? application.build().timeoutOr(options.defaultBuildTimeout())
                        : options.defaultBuildTimeout());
            } catch (final RuntimeException e) {
                return Preparation.failed(failure(FailureStage.FETCH, e), null);
            }
        }
        BuildRun build = null;
        if (application.hasBuild() && !options.skipBuilds() && selection != SourceSelection.SOURCES) {
            progress.building(name);
            final Consumer<String> lines = line -> {
                progress.buildActivity(name, line);
                if (options.verbose()) {
                    progress.buildOutputLine(name, line);
                }
            };
            try {
                build = buildPort.run(application.build(),
                    application.build().timeoutOr(options.defaultBuildTimeout()), output.resolve(BUILD_LOG), lines);
            } catch (final RuntimeException e) {
                return Preparation.failed(failure(FailureStage.BUILD, e), null);
            }
            progress.buildFinished(name, build);
            if (!build.successful()) {
                return Preparation.failed(new ApplicationFailure(FailureStage.BUILD,
                    buildFailure(application, build, options), build.tail()), build);
            }
        }
        progress.resolving(name);
        // Without a repository the folder for copies plays no part; the project is the named or the build directory.
        final Optional<Path> project = application.projectDirectory(copies == null ? Path.of(".") : copies);
        if (project.isPresent()) {
            return fromProject(application, project.get(), selection, options, repository, build);
        }
        try {
            // The footer names the application with its version, otherwise with the version of its first artifact.
            AnalysisInput input = resolutionPort.resolve(application.resolvedAnalysis(),
                application.resolvedClasspath(), options.repository()).withApplication(name,
                    application.version() != null ? application.version()
                        : application.resolvedAnalysis().getFirst().version());
            if (revisionPort != null && application.hasBuild()) {
                // artifacts built from a folder: the state of that folder is the state of the documented project
                final Optional<ProjectRevisionPort.Revision> revision = revisionPort.revision(
                    application.build().directory());
                if (revision.isPresent()) {
                    input = input.withRevision(revision.get().commit(), revision.get().dirty());
                }
            }
            return new Preparation(input, build, null);
        } catch (final RuntimeException e) {
            return Preparation.failed(failure(FailureStage.RESOLUTION, e), build);
        }
    }

    private Preparation fromProject(final Application application, final Path project,
            final SourceSelection selection, final RunOptions options, final CheckedOutRepository repository,
            final BuildRun build) {
        if (projectInput == null) {
            return Preparation.failed(ApplicationFailure.of(FailureStage.RESOLUTION,
                "project directories cannot be read in this run"), build);
        }
        try {
            final ProjectInputService.ProjectInput prepared = projectInput.prepare(application, project, selection,
                options.repository());
            AnalysisInput input = prepared.input();
            if (repository != null) {
                final InputBasis basis = input.basis();
                input = input.withBasis(new InputBasis(basis.kind(), basis.reason(), basis.sources(),
                    new RepositoryOrigin(repository.source().url(), repository.source().requested(),
                        repository.commit()))).withRevision(repository.commit(), false)
                    .withSources(repository.source().url(), repository.directory());
            } else if (revisionPort != null) {
                // the state of the documented project, so that the history can name it
                final Optional<ProjectRevisionPort.Revision> revision = revisionPort.revision(project);
                if (revision.isPresent()) {
                    input = input.withRevision(revision.get().commit(), revision.get().dirty())
                        .withSources(revision.get().remote(), project);
                } else {
                    input = input.withSources(null, project);
                }
            }
            return new Preparation(input, build, null, prepared.release());
        } catch (final DddlensException e) {
            final FailureStage stage = DddlensException.CLASSES_MISSING.equals(e.code())
                || DddlensException.COMPILATION_FAILED.equals(e.code()) ? FailureStage.COMPILATION
                    : FailureStage.RESOLUTION;
            return Preparation.failed(failure(stage, e), build);
        } catch (final RuntimeException e) {
            return Preparation.failed(failure(FailureStage.RESOLUTION, e), build);
        }
    }

    /**
     * Gives the input of a fixed state, analysed in a copy cloned from the project directory, the address of the
     * repository of the project directory itself: the copy only knows the local folder it was cloned from, which
     * links nowhere.
     */
    private Preparation withOrigin(final Preparation copied, final Path project) {
        if (copied.input() == null || revisionPort == null) {
            return copied;
        }
        final String known = copied.input().provenance().sourceRepository();
        if (known != null && !known.startsWith("file:")) {
            return copied;
        }
        final String origin = revisionPort.revision(project).map(ProjectRevisionPort.Revision::remote).orElse(null);
        if (origin == null) {
            return copied;
        }
        return new Preparation(copied.input().withSources(origin, copied.input().provenance().sourceDirectory()),
            copied.build(), copied.failure(), copied.release());
    }

    /**
     * Whether the project directory is at the fixed commit without local changes: then it is the fixed state, with
     * the classes a build there left, and needs no copy.
     */
    private boolean atFixedState(final Path directory, final FixedState fixed) {
        if (revisionPort == null || fixed.commit() == null) {
            return false;
        }
        return revisionPort.revision(directory)
            .filter(revision -> !revision.dirty() && fixed.commit().equals(revision.commit())).isPresent();
    }

    /**
     * Resolves the further sources of process models of an application: files and folders as they are, repositories
     * as copies in the folder for copies, artifacts from the Maven repository. A source that cannot be fetched stays
     * with its problem, so that the analysis reports it.
     *
     * @param sources   the sources the workspace names
     * @param checkouts folder for copies of the workspace; the options may override it
     * @param options   options of the run
     * @return the sources with their places
     */
    public List<ProcessModelSource> processSources(final List<ProcessSource> sources, final Path checkouts,
            final RunOptions options) {
        final Path copies = options.checkouts() != null ? options.checkouts() : checkouts;
        final List<ProcessModelSource> result = new ArrayList<>();
        for (final ProcessSource source : sources) {
            try {
                result.add(switch (source.kind()) {
                    case FILE -> new ProcessModelSource(source.label(), source.path());
                    case REPOSITORY -> new ProcessModelSource(source.label(), checkout(source.repository(), copies,
                        options.fetch(), options.defaultBuildTimeout()).directory().resolve(source.path()));
                    case ARTIFACT -> new ProcessModelSource(source.label(), resolutionPort.resolve(
                        List.of(ArtifactCoordinate.parse(source.artifact())), List.of(), options.repository())
                        .analysisEntries().getFirst());
                });
            } catch (final RuntimeException e) {
                result.add(new ProcessModelSource(source.label(), null, e.getMessage() == null
                    ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
        return result;
    }

    /**
     * Makes sure that a copy of a repository is at a state, e.g. of a project directory for a fixed state or a
     * comparison of two states.
     *
     * @param source  repository and state
     * @param copies  folder for copies
     * @param fetch   whether the state may be fetched
     * @param timeout time limit of fetching
     * @return the copy and its commit
     * @throws DddlensException with {@link DddlensException#FETCH_FAILED} if copies are not supported in this run or
     *         the state cannot be fetched
     */
    public CheckedOutRepository checkout(final RepositorySource source, final Path copies, final boolean fetch,
            final Duration timeout) {
        if (checkoutPort == null || copies == null) {
            throw new DddlensException(DddlensException.FETCH_FAILED, "copies of repositories cannot be made in this "
                + "run");
        }
        return checkoutPort.checkout(source, copies, fetch, timeout);
    }

    /**
     * Describes an exception as the failure of an application.
     *
     * @param stage the stage that failed
     * @param cause the exception
     * @return the failure with the message of the exception, or its class name without message
     */
    public static ApplicationFailure failure(final FailureStage stage, final RuntimeException cause) {
        final String message = cause.getMessage() == null || cause.getMessage().isBlank()
            ? cause.getClass().getSimpleName() : cause.getMessage();
        return ApplicationFailure.of(stage, message);
    }

    /**
     * Names a file relative to the output directory of its application, so that messages shown on the entry page
     * contain no absolute paths of the machine that ran dddlens.
     *
     * @param output output directory of the application
     * @param file   the file, {@code null} for the report
     * @return the relative name with forward slashes
     */
    public static String inOutput(final Path output, final Path file) {
        if (file == null) {
            return "the report";
        }
        return file.startsWith(output) ? output.relativize(file).toString().replace('\\', '/') : file.toString();
    }

    private static String buildFailure(final Application application, final BuildRun build,
            final RunOptions options) {
        final String command = "'" + application.build().command() + "'";
        final String log = "; see " + inOutput(application.output().directory(), build.log());
        return build.timedOut()
            ? "build " + command + " exceeded its time limit of "
                + application.build().timeoutOr(options.defaultBuildTimeout()) + log
            : "build " + command + " ended with exit code " + build.exitCode() + log;
    }

    /**
     * Receives the progress of the preparation; the use cases pass it on to their own receivers.
     */
    public interface PreparationProgress {

        /** Receiver that ignores everything. */
        PreparationProgress NONE = new PreparationProgress() {
        };

        /**
         * Creates a receiver from functions, so that a use case can pass the progress on to its own receiver.
         *
         * @param building        start of a build
         * @param buildActivity   line of a build as a sign of activity
         * @param buildOutputLine line of a build to be shown
         * @param buildFinished   end of a build
         * @param resolving       start of the resolution
         * @return the receiver
         */
        static PreparationProgress of(final java.util.function.Consumer<String> building,
                final java.util.function.BiConsumer<String, String> buildActivity,
                final java.util.function.BiConsumer<String, String> buildOutputLine,
                final java.util.function.BiConsumer<String, BuildRun> buildFinished,
                final java.util.function.Consumer<String> resolving) {
            return new PreparationProgress() {
                @Override
                public void building(final String application) {
                    building.accept(application);
                }

                @Override
                public void buildActivity(final String application, final String line) {
                    buildActivity.accept(application, line);
                }

                @Override
                public void buildOutputLine(final String application, final String line) {
                    buildOutputLine.accept(application, line);
                }

                @Override
                public void buildFinished(final String application, final BuildRun build) {
                    buildFinished.accept(application, build);
                }

                @Override
                public void resolving(final String application) {
                    resolving.accept(application);
                }
            };
        }

        /**
         * The build of an application starts.
         *
         * @param application name of the application
         */
        default void building(final String application) {
        }

        /**
         * The build wrote a line; a sign of activity.
         *
         * @param application name of the application
         * @param line        the line
         */
        default void buildActivity(final String application, final String line) {
        }

        /**
         * The build wrote a line that is to be shown.
         *
         * @param application name of the application
         * @param line        the line
         */
        default void buildOutputLine(final String application, final String line) {
        }

        /**
         * The build ended.
         *
         * @param application name of the application
         * @param build       the build
         */
        default void buildFinished(final String application, final BuildRun build) {
        }

        /**
         * The resolution of the artifacts starts.
         *
         * @param application name of the application
         */
        default void resolving(final String application) {
        }

        /**
         * The repository of the application is fetched or its copy checked.
         *
         * @param application name of the application
         */
        default void fetching(final String application) {
        }
    }

    /**
     * Result of the preparation of one application. Closing it gives compiled sources back, which are kept for the
     * next preparation of the same sources.
     *
     * @param input   class directories, archives and class path; {@code null} after a failure
     * @param build   the build that ran, {@code null} without build
     * @param failure the failure, {@code null} if the application is ready for the analysis
     * @param release gives compiled sources back after the run, or {@code null}
     */
    public record Preparation(AnalysisInput input, BuildRun build, ApplicationFailure failure,
            Runnable release) implements AutoCloseable {

        /**
         * Checks that there is either an input or a failure.
         *
         * @param input   input or {@code null}
         * @param build   build or {@code null}
         * @param failure failure or {@code null}
         * @param release release or {@code null}
         */
        public Preparation {
            if ((input == null) == (failure == null)) {
                throw new IllegalArgumentException("either input or failure");
            }
        }

        /**
         * Creates a preparation without compiled sources.
         *
         * @param input   input or {@code null}
         * @param build   build or {@code null}
         * @param failure failure or {@code null}
         */
        public Preparation(final AnalysisInput input, final BuildRun build, final ApplicationFailure failure) {
            this(input, build, failure, null);
        }

        static Preparation failed(final ApplicationFailure failure, final BuildRun build) {
            return new Preparation(null, build, failure);
        }

        /**
         * Gives compiled sources back, if there are any; closing twice gives them back once.
         */
        @Override
        public void close() {
            if (release != null) {
                release.run();
            }
        }

        /**
         * Tells whether the preparation failed.
         *
         * @return {@code true} with a failure
         */
        public boolean failed() {
            return failure != null;
        }
    }
}
