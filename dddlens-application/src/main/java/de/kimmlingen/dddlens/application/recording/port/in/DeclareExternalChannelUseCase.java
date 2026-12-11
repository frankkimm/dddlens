package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;
import de.kimmlingen.dddlens.application.recording.model.ExternalChannelCommand;

/**
 * Declares in the workspace file that an external system sends to or receives from a contract channel; the next full
 * run uses it.
 */
public interface DeclareExternalChannelUseCase {

    /**
     * Saves the declaration.
     *
     * @param command the external system, the direction, the contract channel and the subscription
     * @return the channels the workspace now declares for the system
     */
    ChannelDeclarationResult execute(ExternalChannelCommand command);
}
