package de.kimmlingen.dddlens.application.history.service;

import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.history.port.out.CodeChangesPort;
import de.kimmlingen.dddlens.domain.workspace.Application;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The changes of the code of the documented projects between two states of the workspace: each state names the
 * commit of its project in the model export, and the repository of the project tells what happened in between.
 */
public class CodeChangesService {

    /** No changes to show: a state does not name the commit of the project. */
    public static final String NO_REVISION = "NO_REVISION";

    /** No changes to show: the project lies in no repository. */
    public static final String NO_REPOSITORY = "NO_REPOSITORY";

    /** No changes to show: a commit is not in the repository of the project, e.g. not fetched yet. */
    public static final String UNKNOWN_COMMIT = "UNKNOWN_COMMIT";

    private static final int LIMIT = 50;

    private final StateSnapshotService states;
    private final WorkspaceRepositoryPort repositories;
    private final CodeChangesPort changes;

    /**
     * Creates the service.
     *
     * @param states       the workspace in its recorded states
     * @param repositories finding the repository of a project and reading its files
     * @param changes      commits and changed files of a project
     */
    public CodeChangesService(final StateSnapshotService states, final WorkspaceRepositoryPort repositories,
            final CodeChangesPort changes) {
        this.states = Objects.requireNonNull(states, "states");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * Returns the changes of the code between two states.
     *
     * @param application name of the application; {@code null} for all
     * @param from        the older state, a commit id of the workspace, or a state of the code
     *                    {@code code:<application>:<commit>}
     * @param to          the newer state, a commit id, {@code WORKING} or a state of the code
     * @return the changes per application
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application or state
     */
    public View.CodeChanges changes(final String application, final String from, final String to) {
        final Optional<CodeState> fromCode = CodeState.of(from);
        final Optional<CodeState> toCode = CodeState.of(to);
        if (fromCode.isPresent() && toCode.isPresent()) {
            // two states of the code of one application: their commits are known
            final LoadedApplication loaded = applications(fromCode.get().application()).getFirst();
            return new View.CodeChanges(from, to, List.of(between(ElementRef.application(loaded.name()), loaded,
                fromCode.get().commit(), toCode.get().commit())));
        }
        final Path root = workspaceRepository();
        final String older = states.resolve(root, from);
        final String newer = StateSnapshotService.WORKING.equals(to) ? to : states.resolve(root, to);
        final List<View.ProjectChanges> projects = new ArrayList<>();
        for (final LoadedApplication loaded : applications(application)) {
            projects.add(project(root, loaded, older, newer));
        }
        return new View.CodeChanges(older, newer, projects);
    }

    /**
     * Returns the difference of one file of a project between two states.
     *
     * @param application name of the application
     * @param from        the older state, a commit id of the workspace
     * @param to          the newer state, a commit id or {@code WORKING}
     * @param path        path of the file relative to the root of the repository of the project
     * @return the lines of the file, marked as unchanged, removed or added
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if a state, the application or a
     *                          commit of the project is unknown
     */
    public View.CodeDiff diff(final String application, final String from, final String to, final String path) {
        if (path == null || path.isBlank() || path.startsWith("/") || path.contains("..")) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Invalid path " + path);
        }
        final LoadedApplication loaded = applications(application).getFirst();
        final Optional<CodeState> fromCode = CodeState.of(from);
        final Optional<CodeState> toCode = CodeState.of(to);
        final String fromCommit;
        final String toCommit;
        if (fromCode.isPresent() && toCode.isPresent()) {
            fromCommit = fromCode.get().commit();
            toCommit = toCode.get().commit();
        } else {
            final Path root = workspaceRepository();
            final String older = states.resolve(root, from);
            final String newer = StateSnapshotService.WORKING.equals(to) ? to : states.resolve(root, to);
            fromCommit = revision(root, loaded, older);
            toCommit = revision(root, loaded, newer);
        }
        final Optional<Path> repository = projectRepository(loaded.application());
        if (fromCommit == null || toCommit == null || repository.isEmpty()) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "No commits of the project of "
                + application);
        }
        final String before = repositories.fileAt(repository.get(), repositories.resolve(repository.get(),
            fromCommit), path).orElse("");
        final String after = repositories.fileAt(repository.get(), repositories.resolve(repository.get(), toCommit),
            path).orElse("");
        return new View.CodeDiff(ElementRef.application(loaded.name()), path, CorrectionResult.excerpt(before, after));
    }

    private View.ProjectChanges project(final Path root, final LoadedApplication loaded, final String from,
            final String to) {
        final ElementRef ref = ElementRef.application(loaded.name());
        return between(ref, loaded, revision(root, loaded, from), revision(root, loaded, to));
    }

    /** The commits and changed files of the project of an application between two of its commits. */
    private View.ProjectChanges between(final ElementRef ref, final LoadedApplication loaded, final String fromCommit,
            final String toCommit) {
        if (fromCommit == null || toCommit == null) {
            return empty(ref, null, fromCommit, toCommit, NO_REVISION);
        }
        final Optional<Path> repository = projectRepository(loaded.application());
        if (repository.isEmpty()) {
            return empty(ref, null, fromCommit, toCommit, NO_REPOSITORY);
        }
        if (fromCommit.equals(toCommit)) {
            return empty(ref, repository.get().toString(), fromCommit, toCommit, null);
        }
        try {
            final CodeChangesPort.Changes found = changes.between(repository.get(), fromCommit, toCommit, LIMIT);
            return new View.ProjectChanges(ref, repository.get().toString(), fromCommit, toCommit, null,
                found.commits().stream().map(commit -> new View.CodeCommit(commit.id(), commit.time(),
                    commit.author(), commit.subject())).toList(), found.more(),
                found.files().stream().map(file -> new View.CodeFile(file.path(), file.added(), file.removed()))
                    .toList());
        } catch (final DddlensException unknown) {
            return empty(ref, repository.get().toString(), fromCommit, toCommit, UNKNOWN_COMMIT);
        }
    }

    private static View.ProjectChanges empty(final ElementRef ref, final String repository, final String from,
            final String to, final String reason) {
        return new View.ProjectChanges(ref, repository, from, to, reason, List.of(), false, List.of());
    }

    /** The commit of the project in a state of the workspace, as its model export names it. */
    private String revision(final Path root, final LoadedApplication loaded, final String state) {
        if (StateSnapshotService.WORKING.equals(state)) {
            return loaded.model() == null ? null : loaded.model().application().revisionCommit();
        }
        return states.model(root, state, loaded.application())
            .map(committed -> committed.model().application().revisionCommit()).orElse(null);
    }

    private Optional<Path> projectRepository(final Application application) {
        final Optional<Path> directory = application.projectDirectory(Path.of("."))
            .or(() -> application.hasBuild() ? Optional.of(application.build().directory()) : Optional.empty());
        if (directory.isEmpty()) {
            return Optional.empty();
        }
        try {
            return repositories.locate(directory.get());
        } catch (final DddlensException noVersionControl) {
            return Optional.empty();
        }
    }

    /**
     * A state of the code of one application, {@code code:<application>:<commit>}, as a comparison of two states of
     * the code names it.
     *
     * @param application name of the application
     * @param commit      full commit of its project
     */
    private record CodeState(String application, String commit) {

        static Optional<CodeState> of(final String state) {
            if (state == null || !state.startsWith(StateSnapshotService.CODE)) {
                return Optional.empty();
            }
            final String rest = state.substring(StateSnapshotService.CODE.length());
            final int colon = rest.lastIndexOf(':');
            return colon <= 0 || colon == rest.length() - 1 ? Optional.empty()
                : Optional.of(new CodeState(rest.substring(0, colon), rest.substring(colon + 1)));
        }
    }

    private Path workspaceRepository() {
        return states.repository().orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE,
            "The workspace lies in no repository"));
    }

    private List<LoadedApplication> applications(final String name) {
        final WorkspaceSnapshot snapshot = states.current();
        if (name == null || name.isBlank()) {
            return List.copyOf(snapshot.applications().values());
        }
        return List.of(snapshot.application(name).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown application " + name)));
    }
}
