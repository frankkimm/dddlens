package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.port.out.RecordingPort;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.recording.RecordingPolicy;
import de.kimmlingen.dddlens.domain.recording.RepositoryState;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.FixedState;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Records the outputs of a run of the open workspace as one commit in its repository: the workspace file, the output
 * folders of the applications, the system overview of a run of all of them, the entry page and the configurations
 * that lie in the repository; nothing else of the repository.
 */
public class RecordingService {

    private static final String INDEX = "index.html";

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceRepositoryPort repositories;
    private final RecordingPort recording;

    private final WorkspaceEditPort edits;
    private final RecordingPolicy policy = new RecordingPolicy();

    /**
     * Creates the service.
     *
     * @param snapshots    the open workspace
     * @param repositories finding the repository of the workspace
     * @param recording    state, changes and commit in the repository
     */
    public RecordingService(final WorkspaceSnapshotService snapshots, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording) {
        this(snapshots, repositories, recording, null);
    }

    /**
     * Creates the service that fixes the analysed commits in the workspace file when it records.
     *
     * @param snapshots    the open workspace
     * @param repositories finding the repository of the workspace
     * @param recording    state, changes and commit in the repository
     * @param edits        editing of the workspace file, or {@code null} to leave it as it is
     */
    public RecordingService(final WorkspaceSnapshotService snapshots, final WorkspaceRepositoryPort repositories,
            final RecordingPort recording, final WorkspaceEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
        this.recording = Objects.requireNonNull(recording, "recording");
        this.edits = edits;
    }

    /**
     * Returns the repository of the open workspace and its state.
     *
     * @return root and state; empty if the workspace is in no repository
     */
    public Optional<Repository> repository() {
        final Workspace workspace = snapshot().workspace();
        return repositories.locate(workspace.directory())
            .map(root -> new Repository(root, recording.state(root)));
    }

    /**
     * Records the outputs of a run, unless the run failed, nothing changed or the repository is not ready.
     *
     * @param applications the applications of the run; empty for all
     * @param successful   {@code true} if every application of the run ended without failure
     * @param text         text of the user before the message; {@code null} for none
     * @return the commit or why there is none
     */
    public RecordResult record(final Set<String> applications, final boolean successful, final String text) {
        final WorkspaceSnapshot snapshot = snapshot();
        final Workspace workspace = snapshot.workspace();
        final Optional<Repository> repository = repository();
        if (repository.isEmpty()) {
            return new RecordResult(false, null, null, List.of(), RecordingPolicy.Reason.NO_REPOSITORY.name(), null);
        }
        final Path root = repository.get().root();
        final boolean all = applications == null || applications.isEmpty()
            || applications.size() == workspace.applications().size();
        final List<Application> selected = workspace.applications().stream()
            .filter(application -> all || applications.contains(application.name())).toList();
        final RepositoryState state = repository.get().state();
        if (successful && state.available() && state.operation() == null && state.identity()) {
            fixCommits(snapshot, selected);
        }
        final List<String> changes = recording.changes(root, paths(workspace, selected, all, root));
        final RecordingPolicy.Reason reason = policy.decide(repository.get().state(), successful, changes);
        if (reason != null) {
            return new RecordResult(false, null, null, changes, reason.name(), null);
        }
        final List<RecordingPolicy.Recorded> recorded = selected.stream()
            .map(application -> new RecordingPolicy.Recorded(application.name(), state(snapshot, application)))
            .toList();
        final String message = policy.message(snapshot.name(), recorded, all, text, workspace.ui().commitMessage());
        try {
            return new RecordResult(true, recording.commit(root, changes, message), message, changes, null, null);
        } catch (final DddlensException e) {
            return new RecordResult(false, null, message, changes, "REJECTED", e.getMessage());
        }
    }

    /**
     * The paths a run writes: workspace file, entry page and record of the runs, output folders, configurations in
     * the repository and, for a run of all applications, the system overview.
     */
    private static List<Path> paths(final Workspace workspace, final List<Application> selected, final boolean all,
            final Path root) {
        final Set<Path> paths = new LinkedHashSet<>();
        paths.add(workspace.file());
        paths.add(workspace.directory().resolve(INDEX));
        paths.add(workspace.directory().resolve(RunRecordPort.FILE_NAME));
        for (final Application application : selected) {
            paths.add(application.output().directory());
            if (application.configFile() != null) {
                paths.add(application.configFile());
            }
        }
        if (all) {
            paths.add(workspace.system().output());
        }
        final Path base = root.toAbsolutePath().normalize();
        final List<Path> inside = new ArrayList<>();
        for (final Path path : paths) {
            final Path absolute = path.toAbsolutePath().normalize();
            if (absolute.startsWith(base)) {
                inside.add(absolute);
            }
        }
        return inside;
    }

    /**
     * Writes the analysed commit of each application with a project directory into the workspace file, so that the
     * recorded state names the code it documents. A tag stays; a project with uncommitted changes gets no commit.
     */
    private void fixCommits(final WorkspaceSnapshot snapshot, final List<Application> selected) {
        if (edits == null) {
            return;
        }
        final Map<String, String> commits = new LinkedHashMap<>();
        for (final Application application : selected) {
            final FixedState fixed = application.project().fixed();
            if (application.project().directory() == null || fixed != null && fixed.tag() != null) {
                continue;
            }
            snapshot.application(application.name()).map(LoadedApplication::model).map(model -> model.application())
                .filter(exported -> exported.revisionCommit() != null && !exported.revisionDirty())
                .filter(exported -> fixed == null || !exported.revisionCommit().equals(fixed.commit()))
                .ifPresent(exported -> commits.put(application.name(), exported.revisionCommit()));
        }
        if (!commits.isEmpty()) {
            final EditableText current = edits.read(snapshot.workspace().file());
            edits.write(current.file(), current.fingerprint(), edits.withCommits(current, commits));
        }
    }

    /** The state of the project of an application: its commit if the export names one, otherwise its version. */
    private static String state(final WorkspaceSnapshot snapshot, final Application application) {
        final Optional<LoadedApplication> loaded = snapshot.application(application.name());
        if (loaded.isPresent() && loaded.get().model() != null) {
            final var exported = loaded.get().model().application();
            if (exported.revisionCommit() != null) {
                return exported.revisionCommit().substring(0, Math.min(7, exported.revisionCommit().length()))
                    + (exported.revisionDirty() ? "-dirty" : "");
            }
            if (exported.version() != null) {
                return exported.version();
            }
        }
        return application.version() == null ? "?" : application.version();
    }

    private WorkspaceSnapshot snapshot() {
        return snapshots.current().orElseThrow(() -> new DddlensException(DddlensException.INVALID_WORKSPACE,
            "No workspace is open"));
    }

    /**
     * The repository of a workspace.
     *
     * @param root  its root folder
     * @param state its state
     */
    public record Repository(Path root, RepositoryState state) {
    }
}
