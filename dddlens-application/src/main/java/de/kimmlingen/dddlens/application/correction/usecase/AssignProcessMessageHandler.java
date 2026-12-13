package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageResult;
import de.kimmlingen.dddlens.application.correction.port.in.AssignProcessMessageUseCase;
import de.kimmlingen.dddlens.application.correction.service.ProcessMessageService;
import java.util.Objects;

/**
 * Saves the assignment of a message of a process to a channel.
 */
public class AssignProcessMessageHandler implements AssignProcessMessageUseCase {

    private final ProcessMessageService messages;

    /**
     * Creates the handler.
     *
     * @param messages writes the assignments
     */
    public AssignProcessMessageHandler(final ProcessMessageService messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProcessMessageResult execute(final ProcessMessageCommand command) {
        return messages.assign(command);
    }
}
