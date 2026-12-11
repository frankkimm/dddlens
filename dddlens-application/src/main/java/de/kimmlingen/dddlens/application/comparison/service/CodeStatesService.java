package de.kimmlingen.dddlens.application.comparison.service;

import de.kimmlingen.dddlens.application.comparison.model.AnalysedState;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Analyses states of the code of an application: resolves a branch, tag or commit of the repository of its project
 * directory, makes sure there is a copy of that commit in the folder for copies and documents the application in it.
 * The repository and the project directory are only read. The outputs stay with the copy, one folder per way of
 * analysing, so that a second comparison of the same commit neither builds nor analyses again.
 */
public class CodeStatesService {

    /** Folder of the outputs inside a copy. */
    public static final String OUTPUTS = ".dddlens-out";

    private static final String REMOTE = "origin/";

    private final WorkspacePreparationService preparation;

    private final DocumentationService documentation;

    private final WorkspaceRepositoryPort repositories;

    /**
     * Creates the service.
     *
     * @param preparation  preparation of applications and copies
     * @param documentation documentation of an application
     * @param repositories  reading git commands
     */
    public CodeStatesService(final WorkspacePreparationService preparation, final DocumentationService documentation,
            final WorkspaceRepositoryPort repositories) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
    }

    /**
     * Resolves a state of the repository of an application to its commit: a branch, tag or commit, and for a branch
     * only on the remote {@code origin/<branch>}.
     *
     * @param application the application; its project directory must be the root of a git repository
     * @param state       branch, tag or commit; {@code null} for what the project directory has checked out
     * @return the full commit
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the application has no such project
     *         directory or the state is unknown
     */
    public String resolve(final Application application, final String state) {
        final Path directory = repository(application);
        final String ref = state == null || state.isBlank() ? "HEAD" : state.strip();
        try {
            return repositories.resolve(directory, ref);
        } catch (final DddlensException unknown) {
            if (ref.startsWith(REMOTE) || "HEAD".equals(ref)) {
                throw unknown;
            }
            try {
                return repositories.resolve(directory, REMOTE + ref);
            } catch (final DddlensException alsoUnknown) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown state '" + ref + "' of "
                    + application.name() + " in " + directory + "; fetch it first, e.g. git fetch origin", unknown);
            }
        }
    }

    /**
     * Documents an application at a commit in the copy of that commit; outputs a former comparison left for the same
     * commit and way are taken as they are.
     *
     * @param application the application
     * @param checkouts   folder for copies
     * @param commit      full commit
     * @param options     options of the run: build, classes or sources
     * @param progress    receiver of progress messages
     * @param analysing   told when the analysis of the prepared copy starts
     * @return the state with its copy and the folder of its outputs
     * @throws DddlensException if the copy cannot be made or the state cannot be documented, with the stage in the
     *         message
     */
    public AnalysedState analyse(final Application application, final Path checkouts, final String commit,
            final RunOptions options, final WorkspacePreparationService.PreparationProgress progress,
            final Runnable analysing) {
        final Path directory = repository(application);
        final CheckedOutRepository copy = preparation.checkout(RepositorySource.state(directory, commit, null),
            checkouts, true, options.defaultBuildTimeout());
        final Path output = copy.directory().resolve(OUTPUTS).resolve(way(application, options));
        if (exported(output)) {
            return new AnalysedState(commit, copy.directory(), output, true);
        }
        final Application moved = application.inCopy(directory, copy.directory(), new OutputLocation(output, true));
        // a state from before the configuration was added takes the current one of the project directory
        final boolean ownConfiguration = Files.isRegularFile(moved.configFile());
        final Application inCopy = ownConfiguration ? moved : moved.withConfigFile(application.configFile());
        try (WorkspacePreparationService.Preparation prepared = preparation.prepare(inCopy, checkouts,
            options.withCurrent(true), progress)) {
            if (prepared.failed()) {
                throw new DddlensException(DddlensException.INVALID_INPUT, application.name() + " at "
                    + commit.substring(0, 12) + ": " + prepared.failure().stage().name().toLowerCase(Locale.ROOT)
                    + " failed: " + prepared.failure().message());
            }
            analysing.run();
            // with the configuration of today, types it names but this state does not have are left out
            final BuiltModel model = ownConfiguration
                ? documentation.buildModel(inCopy.configFile(), prepared.input(), inCopy.strict())
                : documentation.buildModelTolerant(inCopy.configFile(), prepared.input(), inCopy.strict());
            documentation.generate(model, prepared.input(), output, false);
        }
        return new AnalysedState(commit, copy.directory(), output, false);
    }

    /**
     * Folder of the outputs of a state analysed in a given way.
     *
     * @param application the application
     * @param options     options of the run
     * @return {@code build}, {@code classes} or {@code sources}
     */
    static String way(final Application application, final RunOptions options) {
        final SourceSelection selection = options.source() != null ? options.source()
            : application.project().selection();
        if (selection == SourceSelection.SOURCES) {
            return "sources";
        }
        return options.skipBuilds() || !application.hasBuild() ? "classes" : "build";
    }

    private static boolean exported(final Path output) {
        return DiffService.EXPORT_FILES.stream().map(output::resolve).anyMatch(Files::isRegularFile);
    }

    /**
     * Finds an application of a workspace file.
     *
     * @param workspaceFile the workspace file
     * @param name          name of the application
     * @return the application
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the workspace has no such application
     */
    public Application application(final Path workspaceFile, final String name) {
        return preparation.load(workspaceFile).applications().stream()
            .filter(candidate -> candidate.name().equals(name)).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT, "Unknown application '" + name
                + "' in " + workspaceFile));
    }

    /**
     * Returns the project directory of an application as root of its repository.
     *
     * @param application the application
     * @return the project directory
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the application has no project
     *         directory or it is not the root of a git repository
     */
    public Path repository(final Application application) {
        final Path directory = application.project().directory();
        if (directory == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Application " + application.name()
                + " has no project directory; states can only be compared for a project directory");
        }
        final Optional<Path> root = repositories.locate(directory);
        if (root.isEmpty() || !root.get().toAbsolutePath().normalize().equals(directory.toAbsolutePath().normalize())) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The project directory " + directory + " of "
                + application.name() + " is not the root of a git repository");
        }
        return directory;
    }
}
