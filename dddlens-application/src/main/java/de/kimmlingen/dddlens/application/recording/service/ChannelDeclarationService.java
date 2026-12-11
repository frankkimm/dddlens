package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.ChannelAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;
import de.kimmlingen.dddlens.application.recording.model.ExternalChannelCommand;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.system.ChannelUse;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Writes channels into the workspace file of the open workspace where the automatic assignment does not hold: which
 * contract channel a channel of the code belongs to, and which contract channels an external system sends to or
 * receives from. An existing entry of the same key or contract channel is replaced.
 */
public class ChannelDeclarationService {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceEditPort edits;

    /**
     * Creates the service.
     *
     * @param snapshots the open workspace
     * @param edits     writing the workspace file
     */
    public ChannelDeclarationService(final WorkspaceSnapshotService snapshots, final WorkspaceEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * Assigns a channel of the code of an application to a contract channel.
     *
     * @param command the application, the key and the contract channel
     * @return the channels the workspace now assigns for the application
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application or contract
     *                          channel
     */
    public ChannelDeclarationResult assign(final ChannelAssignmentCommand command) {
        final WorkspaceSnapshot snapshot = open();
        final Workspace workspace = snapshot.workspace();
        if (workspace.applications().stream()
            .noneMatch(application -> application.name().equals(command.application()))) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + command.application());
        }
        known(snapshot, command.contract());
        final EditableText text = edits.read(workspace.file());
        edits.write(workspace.file(), text.fingerprint(), edits.withChannelAssignment(text, command.application(),
            command.key().strip(), command.contract().strip()));
        final Workspace changed = snapshots.open(workspace.file()).workspace();
        return new ChannelDeclarationResult(command.application(), changed.contracts(command.application())
            .channels().stream().map(channel -> channel.key() + " → " + channel.contract()).toList());
    }

    /**
     * Declares that an external system sends to or receives from a contract channel.
     *
     * @param command the external system, the direction, the contract channel and the subscription
     * @return the channels the workspace now declares for the system
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown external system or
     *                          contract channel
     */
    public ChannelDeclarationResult declareExternal(final ExternalChannelCommand command) {
        final WorkspaceSnapshot snapshot = open();
        final Workspace workspace = snapshot.workspace();
        if (workspace.external(command.system()) == null) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown external system "
                + command.system());
        }
        known(snapshot, command.contract());
        final EditableText text = edits.read(workspace.file());
        edits.write(workspace.file(), text.fingerprint(), edits.withExternalChannel(text, command.system(),
            command.sends(), command.contract().strip(), command.subscription()));
        final ExternalSystem changed = snapshots.open(workspace.file()).workspace().external(command.system());
        final List<String> channels = new ArrayList<>();
        changed.sends().forEach(use -> channels.add("sends " + text(use)));
        changed.receives().forEach(use -> channels.add("receives " + text(use)));
        return new ChannelDeclarationResult(command.system(), channels);
    }

    private WorkspaceSnapshot open() {
        return snapshots.current().orElseThrow(() -> new DddlensException(DddlensException.INVALID_WORKSPACE,
            "No workspace is open"));
    }

    /**
     * Rejects a contract channel the last run did not read; without a run with contracts nothing is checked.
     */
    private static void known(final WorkspaceSnapshot snapshot, final String contract) {
        final List<String> channels = snapshot.system() == null ? List.of() : snapshot.system().contractChannels();
        final String wanted = contract.strip();
        if (!channels.isEmpty() && channels.stream().noneMatch(channel -> channel.equals(wanted)
            || channel.endsWith("#" + wanted))) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown contract channel " + wanted);
        }
    }

    private static String text(final ChannelUse use) {
        return use.contract() + (use.subscription() == null ? "" : " (" + use.subscription() + ")");
    }
}
