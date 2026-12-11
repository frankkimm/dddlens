package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;
import de.kimmlingen.dddlens.application.recording.model.ExternalChannelCommand;
import de.kimmlingen.dddlens.application.recording.port.in.DeclareExternalChannelUseCase;
import de.kimmlingen.dddlens.application.recording.service.ChannelDeclarationService;
import java.util.Objects;

/**
 * Declares a channel of an external system through the service.
 */
public class DeclareExternalChannelHandler implements DeclareExternalChannelUseCase {

    private final ChannelDeclarationService declarations;

    /**
     * Creates the handler.
     *
     * @param declarations the service
     */
    public DeclareExternalChannelHandler(final ChannelDeclarationService declarations) {
        this.declarations = Objects.requireNonNull(declarations, "declarations");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ChannelDeclarationResult execute(final ExternalChannelCommand command) {
        return declarations.declareExternal(command);
    }
}
