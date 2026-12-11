package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.comparison.service.CodeStatesService;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The open workspace as it was in a recorded state: its model exports and system overview read from a commit of its
 * repository, so that every view can show an earlier state. The working state is the open workspace itself.
 */
public class StateSnapshotService {

    /** Name of the state of the files in the folder, not committed yet. */
    public static final String WORKING = "WORKING";

    /** Prefix of a state of the code of one application: {@code code:<application>:<commit>}. */
    public static final String CODE = "code:";

    private static final int CACHED_STATES = 8;

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceRepositoryPort repositories;
    private final DiffService diffs;
    private final Map<String, State> cache = new LinkedHashMap<>(CACHED_STATES, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<String, State> eldest) {
            return size() > CACHED_STATES;
        }
    };

    /**
     * Creates the service.
     *
     * @param snapshots    the open workspace
     * @param repositories finding the repository and reading committed files
     * @param diffs        reading model exports and the system overview
     */
    public StateSnapshotService(final WorkspaceSnapshotService snapshots, final WorkspaceRepositoryPort repositories,
            final DiffService diffs) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
        this.diffs = Objects.requireNonNull(diffs, "diffs");
    }

    /**
     * Returns the open workspace.
     *
     * @return the workspace as it is in the folder
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if no workspace is open
     */
    public WorkspaceSnapshot current() {
        return snapshots.current().orElseThrow(() -> new DddlensException(DddlensException.INVALID_WORKSPACE,
            "No workspace is open"));
    }

    /**
     * Returns the root of the repository the open workspace lies in.
     *
     * @return the root, empty if the workspace is not in a Git repository
     */
    public Optional<Path> repository() {
        return repositories.locate(current().workspace().directory()).map(path -> path.toAbsolutePath().normalize());
    }

    /**
     * Returns the possible paths of the model export of an application, relative to a repository.
     *
     * @param repository  root of the repository
     * @param application the application
     * @return the paths, the current file name first
     */
    public List<String> exportPaths(final Path repository, final Application application) {
        final Path output = application.output().directory().toAbsolutePath().normalize();
        return DiffService.EXPORT_FILES.stream().map(output::resolve).map(path -> relative(repository, path))
            .toList();
    }

    /**
     * Returns the path of the system overview export, relative to a repository.
     *
     * @param repository root of the repository
     * @return the path
     */
    public String systemPath(final Path repository) {
        return relative(repository, current().workspace().system().output().toAbsolutePath().normalize()
            .resolve(DiffService.SYSTEM_FILE));
    }

    /**
     * Returns the workspace in a state with its index.
     *
     * @param state a commit, a reference such as {@code HEAD}, or {@link #WORKING}
     * @return the workspace in that state; applications without a readable model export in it have none
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if the state is unknown or the
     *                          workspace is not in a repository
     */
    public State state(final String state) {
        final WorkspaceSnapshot current = current();
        if (state == null || state.isBlank() || WORKING.equals(state)) {
            return new State(WORKING, current, snapshots.index().orElseThrow());
        }
        if (state.startsWith(CODE)) {
            return codeState(current, state);
        }
        final Path repository = repository().orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "The workspace is not in a Git repository"));
        final String commit = resolve(repository, state);
        synchronized (cache) {
            final State cached = cache.get(commit);
            if (cached != null && cached.snapshot().workspace().equals(current.workspace())) {
                return cached;
            }
        }
        final Map<String, LoadedApplication> applications = new LinkedHashMap<>();
        for (final LoadedApplication loaded : current.applications().values()) {
            final Optional<Committed> model = model(repository, commit, loaded.application());
            applications.put(loaded.name(), new LoadedApplication(loaded.application(),
                model.map(Committed::model).orElse(null), model.map(Committed::file).orElse(null), null, null,
                false));
        }
        final ExportedSystem system = repositories.fileAt(repository, commit, systemPath(repository))
            .map(json -> readSystem(json, commit)).orElse(null);
        final WorkspaceSnapshot snapshot = new WorkspaceSnapshot(current.workspace(), applications, system,
            Map.of());
        final State loaded = new State(commit, snapshot, WorkspaceIndex.of(snapshot));
        synchronized (cache) {
            cache.put(commit, loaded);
        }
        return loaded;
    }

    /**
     * Reads the model export of an application in a commit.
     *
     * @param repository  root of the repository
     * @param commit      full commit id
     * @param application the application
     * @return the export with its file, empty if the commit has none or it cannot be read
     */
    public Optional<Committed> model(final Path repository, final String commit, final Application application) {
        try {
            return read(repository, commit, application);
        } catch (final DddlensException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * Reads the model export of an application in a commit and fails if it cannot be read.
     *
     * @param repository  root of the repository
     * @param commit      full commit id
     * @param application the application
     * @return the export with its file, empty if the commit has none
     * @throws DddlensException if the export exists but cannot be read, e.g. in an older format
     */
    public Optional<Committed> read(final Path repository, final String commit, final Application application) {
        for (final String path : exportPaths(repository, application)) {
            final Optional<String> json = repositories.fileAt(repository, commit, path);
            if (json.isPresent()) {
                final ExportedModel model = diffs.readModel(json.get(), application.name() + "@"
                    + commit.substring(0, Math.min(7, commit.length())));
                return Optional.of(new Committed(model, repository.resolve(path)));
            }
        }
        return Optional.empty();
    }

    /**
     * Resolves a state to a full commit id.
     *
     * @param repository root of the repository
     * @param state      commit or reference
     * @return the full id
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if it does not exist
     */
    public String resolve(final Path repository, final String state) {
        try {
            return repositories.resolve(repository, state);
        } catch (final DddlensException unknown) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown state " + state, unknown);
        }
    }

    /**
     * A state of the code of one application, {@code code:<application>:<commit>}: the open workspace with that
     * application as a comparison of two states of its code left it in the copy of the commit.
     */
    private State codeState(final WorkspaceSnapshot current, final String state) {
        final String[] parts = state.split(":", 3);
        if (parts.length != 3) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown state " + state);
        }
        final LoadedApplication loaded = current.applications().get(parts[1]);
        if (loaded == null || loaded.application().project().directory() == null) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application in state " + state);
        }
        final Path copy = current.workspace().checkouts().resolve(RepositorySource.state(
            loaded.application().project().directory(), parts[2], null).checkoutPath());
        final Path outputs = copy.resolve(CodeStatesService.OUTPUTS);
        final Optional<Path> file;
        try (Stream<Path> ways = Files.isDirectory(outputs) ? Files.list(outputs) : Stream.empty()) {
            file = ways.flatMap(way -> DiffService.EXPORT_FILES.stream().map(way::resolve))
                .filter(Files::isRegularFile).max(Comparator.comparing(StateSnapshotService::modified));
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Cannot read state " + state, e);
        }
        final String json = file.flatMap(diffs::readFile).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "State " + state + " has not been compared yet"));
        final ExportedModel model = diffs.readModel(json, parts[1] + "@"
            + parts[2].substring(0, Math.min(12, parts[2].length())));
        final Map<String, LoadedApplication> applications = new LinkedHashMap<>(current.applications());
        applications.put(parts[1], new LoadedApplication(loaded.application(), model, file.get(), null, null, false));
        final WorkspaceSnapshot snapshot = new WorkspaceSnapshot(current.workspace(), applications, current.system(),
            Map.of());
        return new State(state, snapshot, WorkspaceIndex.of(snapshot));
    }

    private static FileTime modified(final Path path) {
        try {
            return Files.getLastModifiedTime(path);
        } catch (final IOException e) {
            return FileTime.fromMillis(0);
        }
    }

    private ExportedSystem readSystem(final String json, final String commit) {
        try {
            return diffs.readSystem(json, "system@" + commit.substring(0, Math.min(7, commit.length())));
        } catch (final DddlensException unreadable) {
            return null;
        }
    }

    private static String relative(final Path repository, final Path path) {
        return repository.relativize(path).toString().replace('\\', '/');
    }

    /**
     * The workspace in a state.
     *
     * @param id       full commit id, or {@link #WORKING}
     * @param snapshot the workspace in that state
     * @param index    its index
     */
    public record State(String id, WorkspaceSnapshot snapshot, WorkspaceIndex index) {
    }

    /**
     * A model export read from a commit.
     *
     * @param model the export
     * @param file  where it lies in the folder of the workspace
     */
    public record Committed(ExportedModel model, Path file) {
    }
}
