package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceResult;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.workspace.ProcessSource;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.Objects;

/**
 * Writes further sources of process models of an application into the workspace file.
 */
public class ProcessSourceService {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceEditPort edits;

    /**
     * Creates the service.
     *
     * @param snapshots the open workspace
     * @param edits     reads and writes the workspace file
     */
    public ProcessSourceService(final WorkspaceSnapshotService snapshots, final WorkspaceEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * Adds the source; an equal source is not added twice.
     *
     * @param command the application and the source
     * @return the sources the workspace now names for the application
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application and with
     *                          {@link DddlensException#INVALID_WORKSPACE} without open workspace
     */
    public ProcessSourceResult add(final ProcessSourceCommand command) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final Workspace workspace = snapshot.workspace();
        if (workspace.application(command.application()) == null) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + command.application());
        }
        final EditableText text = edits.read(workspace.file());
        edits.write(workspace.file(), text.fingerprint(), edits.withProcessSource(text, command.application(),
            command.entry()));
        final Workspace changed = snapshots.open(workspace.file()).workspace();
        return new ProcessSourceResult(command.application(), changed.contracts(command.application()).processes()
            .stream().map(ProcessSource::label).toList());
    }
}
