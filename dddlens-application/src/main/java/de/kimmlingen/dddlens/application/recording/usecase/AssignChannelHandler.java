package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.recording.model.ChannelAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;
import de.kimmlingen.dddlens.application.recording.port.in.AssignChannelUseCase;
import de.kimmlingen.dddlens.application.recording.service.ChannelDeclarationService;
import java.util.Objects;

/**
 * Assigns a channel to a contract channel through the service.
 */
public class AssignChannelHandler implements AssignChannelUseCase {

    private final ChannelDeclarationService declarations;

    /**
     * Creates the handler.
     *
     * @param declarations the service
     */
    public AssignChannelHandler(final ChannelDeclarationService declarations) {
        this.declarations = Objects.requireNonNull(declarations, "declarations");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ChannelDeclarationResult execute(final ChannelAssignmentCommand command) {
        return declarations.assign(command);
    }
}
