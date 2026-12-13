package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentResult;
import de.kimmlingen.dddlens.application.recording.port.in.AssignDeploymentUseCase;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Adds images and charts to the entry {@code deployment} of an application in the workspace file of the open
 * workspace; names it lists already stay.
 */
public class AssignDeploymentHandler implements AssignDeploymentUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceEditPort edits;

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param edits     writing the workspace file
     */
    public AssignDeploymentHandler(final WorkspaceSnapshotService snapshots, final WorkspaceEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public DeploymentAssignmentResult execute(final DeploymentAssignmentCommand command) {
        final Workspace workspace = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open")).workspace();
        if (workspace.applications().stream()
            .noneMatch(application -> application.name().equals(command.application()))) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + command.application());
        }
        final EditableText text = edits.read(workspace.file());
        edits.write(workspace.file(), text.fingerprint(), edits.withDeploymentHints(text, command.application(),
            command.images(), command.charts()));
        final Optional<DeploymentSettings.Hints> hints = snapshots.open(workspace.file()).workspace().deployment()
            .hints(command.application());
        return new DeploymentAssignmentResult(command.application(), hints.map(DeploymentSettings.Hints::images)
            .orElse(List.of()), hints.map(DeploymentSettings.Hints::charts).orElse(List.of()));
    }
}
