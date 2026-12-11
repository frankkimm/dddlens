package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.recording.model.PrefixCommand;
import de.kimmlingen.dddlens.application.recording.model.PrefixResult;
import de.kimmlingen.dddlens.application.recording.port.in.SetPrefixUseCase;
import de.kimmlingen.dddlens.application.recording.service.PrefixService;
import java.util.Objects;

/**
 * Sets a prefix of a frontend through the service.
 */
public class SetPrefixHandler implements SetPrefixUseCase {

    private final PrefixService prefixes;

    /**
     * Creates the handler.
     *
     * @param prefixes the service
     */
    public SetPrefixHandler(final PrefixService prefixes) {
        this.prefixes = Objects.requireNonNull(prefixes, "prefixes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public PrefixResult execute(final PrefixCommand command) {
        return prefixes.set(command);
    }
}
