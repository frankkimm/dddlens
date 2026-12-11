package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.port.in.LoadViewUseCase;
import de.kimmlingen.dddlens.application.exploration.service.StateSnapshotService;
import de.kimmlingen.dddlens.application.exploration.service.ViewAssemblyService;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import java.util.Objects;
import java.util.Optional;

/**
 * Loads a view of the open workspace: reads its outputs again if they changed and assembles the view; a view in a
 * recorded state is assembled from the exports of that commit.
 */
public class LoadViewHandler implements LoadViewUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final ViewAssemblyService views;
    private final StateSnapshotService states;

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param views     assembly of the views
     * @param states    the workspace in its recorded states
     */
    public LoadViewHandler(final WorkspaceSnapshotService snapshots, final ViewAssemblyService views,
            final StateSnapshotService states) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.views = Objects.requireNonNull(views, "views");
        this.states = Objects.requireNonNull(states, "states");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View execute(final ViewQuery query) {
        Objects.requireNonNull(query, "query");
        final Optional<WorkspaceSnapshot> snapshot = snapshots.current();
        if (snapshot.isEmpty()) {
            if (query instanceof ViewQuery.Status) {
                return views.closed();
            }
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "No workspace is open");
        }
        if (query instanceof ViewQuery.At at) {
            final StateSnapshotService.State state = states.state(at.state());
            return views.assemble(state.snapshot(), state.index(), at.query());
        }
        final WorkspaceIndex index = snapshots.index().orElseThrow();
        return views.assemble(snapshot.get(), index, query);
    }
}
