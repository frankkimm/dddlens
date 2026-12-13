package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceResult;

/**
 * Adds a further source of process models to an application in the workspace file; the next full run reads it.
 */
public interface AddProcessSourceUseCase {

    /**
     * Saves the source.
     *
     * @param command the application and the source
     * @return the sources the workspace now names for the application
     */
    ProcessSourceResult execute(ProcessSourceCommand command);
}
