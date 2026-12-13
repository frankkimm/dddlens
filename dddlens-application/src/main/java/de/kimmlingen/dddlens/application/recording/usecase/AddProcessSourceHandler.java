package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceResult;
import de.kimmlingen.dddlens.application.recording.port.in.AddProcessSourceUseCase;
import de.kimmlingen.dddlens.application.recording.service.ProcessSourceService;
import java.util.Objects;

/**
 * Adds a source of process models through the service.
 */
public class AddProcessSourceHandler implements AddProcessSourceUseCase {

    private final ProcessSourceService sources;

    /**
     * Creates the handler.
     *
     * @param sources the service
     */
    public AddProcessSourceHandler(final ProcessSourceService sources) {
        this.sources = Objects.requireNonNull(sources, "sources");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProcessSourceResult execute(final ProcessSourceCommand command) {
        return sources.add(command);
    }
}
