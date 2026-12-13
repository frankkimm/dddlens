package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageResult;

/**
 * Assigns a message of a process to a channel in the configuration of the application; the next run uses it.
 */
public interface AssignProcessMessageUseCase {

    /**
     * Saves the assignment.
     *
     * @param command the application, the message and the channel or contract channel
     * @return the assignments the configuration now holds
     */
    ProcessMessageResult execute(ProcessMessageCommand command);
}
