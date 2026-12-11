package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.recording.model.PrefixCommand;
import de.kimmlingen.dddlens.application.recording.model.PrefixResult;

/**
 * Sets which application serves a prefix of the addresses of a frontend, in the workspace file; the next full run
 * matches the calls with it.
 */
public interface SetPrefixUseCase {

    /**
     * Sets or removes a prefix.
     *
     * @param command the frontend, the prefix and its application
     * @return the prefixes of the frontend now
     */
    PrefixResult execute(PrefixCommand command);
}
