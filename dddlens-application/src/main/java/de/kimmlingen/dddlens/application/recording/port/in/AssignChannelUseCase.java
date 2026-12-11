package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.recording.model.ChannelAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;

/**
 * Assigns a channel of the code to a contract channel in the workspace file; the next full run uses it.
 */
public interface AssignChannelUseCase {

    /**
     * Saves the assignment.
     *
     * @param command the application, the key of the channel and the contract channel
     * @return the channels the workspace now assigns for the application
     */
    ChannelDeclarationResult execute(ChannelAssignmentCommand command);
}
