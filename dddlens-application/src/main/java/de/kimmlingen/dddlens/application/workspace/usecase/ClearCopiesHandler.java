package de.kimmlingen.dddlens.application.workspace.usecase;

import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import de.kimmlingen.dddlens.application.workspace.model.StateCopy;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.out.StateCopiesPort;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lists the copies of states of a workspace and removes the old ones.
 */
public class ClearCopiesHandler implements ClearCopiesUseCase {

    private final WorkspacePreparationService preparation;

    private final StateCopiesPort copies;

    private final Clock clock;

    /**
     * Creates the handler.
     *
     * @param preparation reading the workspace
     * @param copies      the copies
     * @param clock       the time for the age of copies
     */
    public ClearCopiesHandler(final WorkspacePreparationService preparation, final StateCopiesPort copies,
            final Clock clock) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.copies = Objects.requireNonNull(copies, "copies");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ClearedCopies execute(final ClearCopiesCommand command) {
        final Workspace workspace = preparation.load(command.workspaceFile());
        final Set<String> fixed = workspace.applications().stream().map(Application::project)
            .filter(project -> project.fixed() != null && project.fixed().commit() != null)
            .map(project -> project.fixed().commit()).collect(Collectors.toSet());
        final Instant before = command.olderThan() == null ? null : clock.instant().minus(command.olderThan());
        final List<StateCopy> found = copies.list(workspace.checkouts());
        final List<StateCopy> removed = new ArrayList<>();
        final List<StateCopy> kept = new ArrayList<>();
        for (final StateCopy copy : found) {
            if (before != null && copy.lastUsed().isAfter(before)) {
                continue;
            }
            if (!command.all() && copy.commit() != null && fixed.contains(copy.commit())) {
                kept.add(copy);
                continue;
            }
            if (!command.dryRun()) {
                copies.delete(copy.folder());
            }
            removed.add(copy);
        }
        return new ClearedCopies(found, removed, kept);
    }
}
