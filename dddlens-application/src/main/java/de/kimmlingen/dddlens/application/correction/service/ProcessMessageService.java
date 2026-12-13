package de.kimmlingen.dddlens.application.correction.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageResult;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Writes the assignment of a message of a process to a channel under {@code processes.messages} of the configuration
 * of an application; an entry for the same message is replaced.
 */
public class ProcessMessageService {

    private final WorkspaceSnapshotService snapshots;
    private final ConfigurationEditPort edits;

    /**
     * Creates the service.
     *
     * @param snapshots the open workspace
     * @param edits     changing configuration files as text
     */
    public ProcessMessageService(final WorkspaceSnapshotService snapshots, final ConfigurationEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * Saves the assignment.
     *
     * @param command the application, the message and the channel or contract channel
     * @return the assignments the configuration now holds
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_INPUT} if it has no configuration file, with
     *                          {@link DddlensException#INVALID_CONFIGURATION} if the file cannot take the assignment
     */
    public ProcessMessageResult assign(final ProcessMessageCommand command) {
        final LoadedApplication loaded = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open")).application(command.application())
            .orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + command.application()));
        final Path file = loaded.application().configFile();
        if (file == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + command.application()
                + " has no configuration file.");
        }
        final EditableText text = edits.read(file);
        final String changed = edits.edit(text, new ConfigurationChange.SetProcessMessage(command.message(),
            command.channel(), command.contract()));
        final EditableText written = edits.write(file, text.fingerprint(), changed);
        return new ProcessMessageResult(command.application(), written.file().toString(),
            edits.configuration(file, written.text()).processes().messages().stream().map(mapping ->
                mapping.message() + " → " + (mapping.contract() == null || mapping.contract().isBlank()
                    ? mapping.channel() : mapping.contract()))
                .toList());
    }
}
