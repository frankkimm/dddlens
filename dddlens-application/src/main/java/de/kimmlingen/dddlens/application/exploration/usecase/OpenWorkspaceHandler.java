package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenWorkspaceUseCase;
import de.kimmlingen.dddlens.application.exploration.service.ViewAssemblyService;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Opens a workspace file for the web UI and returns its state; afterwards it starts what is to be prepared for the
 * open workspace, e.g. reading the types of its applications in the background for the rules and parts.
 */
public class OpenWorkspaceHandler implements OpenWorkspaceUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final ViewAssemblyService views;
    private final Runnable afterOpen;

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param views     assembly of the views
     * @param afterOpen started after each opening; it must not wait for long work
     */
    public OpenWorkspaceHandler(final WorkspaceSnapshotService snapshots, final ViewAssemblyService views,
            final Runnable afterOpen) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.views = Objects.requireNonNull(views, "views");
        this.afterOpen = Objects.requireNonNull(afterOpen, "afterOpen");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Status execute(final Path workspaceFile) {
        final View.Status status = views.status(snapshots.open(Objects.requireNonNull(workspaceFile,
            "workspaceFile")));
        afterOpen.run();
        return status;
    }
}
