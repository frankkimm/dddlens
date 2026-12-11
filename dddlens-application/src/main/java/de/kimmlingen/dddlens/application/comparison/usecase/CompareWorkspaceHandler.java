package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceTextPort;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Compares two states of a workspace kept in version control. Each state is read with its own workspace file, because
 * output directories may have moved; the exports come from the commits or, for the working copy, from disk. Only
 * reading commands of the version control run.
 */
public class CompareWorkspaceHandler implements CompareWorkspaceUseCase {

    private static final int SHORT_COMMIT = 7;

    private final WorkspaceRepositoryPort repository;

    private final WorkspaceTextPort workspaces;

    private final DiffService diffs;

    /**
     * Creates the handler.
     *
     * @param repository reads states of the repository
     * @param workspaces reads workspace files
     * @param diffs      shared steps of the comparisons
     */
    public CompareWorkspaceHandler(final WorkspaceRepositoryPort repository, final WorkspaceTextPort workspaces,
            final DiffService diffs) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
        this.diffs = Objects.requireNonNull(diffs, "diffs");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public WorkspaceDiff execute(final CompareWorkspaceCommand command) {
        final Path file = command.workspaceFile();
        final Path root = repository.locate(file.getParent()).orElseThrow(() -> DiffService.invalid(
            "The workspace " + file + " lies in no repository"));
        final String from = repository.resolve(root, command.fromRef());
        final String to = command.toRef() == null ? null : repository.resolve(root, command.toRef());
        final String workspacePath = relative(root, file).orElseThrow();
        final Optional<String> toText = read(root, to, workspacePath);
        final Optional<String> fromText = read(root, from, workspacePath).or(() -> toText);
        final Workspace newer = workspaces.parse(file, toText.or(() -> fromText).orElseThrow(() ->
            DiffService.invalid("The workspace file " + workspacePath + " exists in neither state")));
        final Workspace older = workspaces.parse(file, fromText.orElseThrow());
        final Set<String> selection = command.applications();
        for (final String name : selection) {
            if (newer.application(name) == null && older.application(name) == null) {
                throw DiffService.invalid("Unknown application " + name + " in " + file.getFileName());
            }
        }
        final List<ApplicationDiff> applications = new ArrayList<>();
        for (final String name : names(older, newer)) {
            if (selection.isEmpty() || selection.contains(name)) {
                applications.add(application(name, older.application(name), newer.application(name), root, from,
                    to));
            }
        }
        SystemDiff system = null;
        String skipped = WorkspaceDiff.SKIPPED_SELECTION;
        if (selection.isEmpty()) {
            final Optional<String> before = relative(root, older.system().output().resolve(DiffService.SYSTEM_FILE))
                .flatMap(path -> read(root, from, path));
            final Optional<String> after = relative(root, newer.system().output().resolve(DiffService.SYSTEM_FILE))
                .flatMap(path -> read(root, to, path));
            if (before.isPresent() && after.isPresent()) {
                system = diffs.compare(diffs.readSystem(before.get(), label(from)),
                    diffs.readSystem(after.get(), label(to)));
                skipped = null;
            } else {
                skipped = WorkspaceDiff.SKIPPED_MISSING;
            }
        }
        final String name = file.getFileName().toString().replaceFirst("\\.[^.]*$", "");
        return diffs.finish(new WorkspaceDiff(name, label(from), label(to), applications, system, skipped, null,
            null, null, null), command.conditions(), command.output());
    }

    private ApplicationDiff application(final String name, final Application before, final Application after,
            final Path root, final String from, final String to) {
        if (before == null) {
            return new ApplicationDiff(name, ApplicationDiff.State.ADDED, null, null);
        }
        if (after == null) {
            return new ApplicationDiff(name, ApplicationDiff.State.REMOVED, null, null);
        }
        final Optional<String> beforePath = relative(root, before.output().directory());
        final Optional<String> afterPath = relative(root, after.output().directory());
        if (beforePath.isEmpty() || afterPath.isEmpty()) {
            return new ApplicationDiff(name, ApplicationDiff.State.NOT_COMPARABLE, ApplicationDiff.OUTSIDE_REPOSITORY,
                null);
        }
        final Optional<String> older = readExport(root, from, beforePath.get());
        final Optional<String> newer = readExport(root, to, afterPath.get());
        if (older.isEmpty() || newer.isEmpty()) {
            return new ApplicationDiff(name, ApplicationDiff.State.NOT_COMPARABLE, older.isEmpty() && newer.isEmpty()
                ? ApplicationDiff.MISSING_IN_BOTH : older.isEmpty() ? ApplicationDiff.MISSING_IN_FROM
                : ApplicationDiff.MISSING_IN_TO, null);
        }
        return new ApplicationDiff(name, ApplicationDiff.State.COMPARED, null, diffs.compare(
            diffs.readModel(older.get(), label(from)), diffs.readModel(newer.get(), label(to))));
    }

    /**
     * Names of the applications: those of the newer state in their order, then those only in the older state.
     */
    private static Set<String> names(final Workspace older, final Workspace newer) {
        final Set<String> names = new LinkedHashSet<>();
        newer.applications().forEach(application -> names.add(application.name()));
        older.applications().forEach(application -> names.add(application.name()));
        return names;
    }

    private static Optional<String> relative(final Path root, final Path path) {
        final Path normalized = path.toAbsolutePath().normalize();
        if (!normalized.startsWith(root)) {
            return Optional.empty();
        }
        return Optional.of(root.relativize(normalized).toString().replace('\\', '/'));
    }

    /**
     * Names a state for reports: the shortened commit, or the working copy.
     */
    private static String label(final String commit) {
        return commit == null ? WorkspaceDiff.WORKING_COPY
            : commit.substring(0, Math.min(SHORT_COMMIT, commit.length()));
    }

    /**
     * Reads a file of a state: of the commit, or from disk for the working copy ({@code null}).
     */
    private Optional<String> read(final Path root, final String commit, final String path) {
        return commit == null ? diffs.readFile(root.resolve(path)) : repository.fileAt(root, commit, path);
    }

    private Optional<String> readExport(final Path root, final String commit, final String directory) {
        for (final String file : DiffService.EXPORT_FILES) {
            final Optional<String> content = read(root, commit, directory.isEmpty() ? file : directory + "/" + file);
            if (content.isPresent()) {
                return content;
            }
        }
        return Optional.empty();
    }
}
