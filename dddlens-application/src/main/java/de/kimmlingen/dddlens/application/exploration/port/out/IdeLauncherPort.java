package de.kimmlingen.dddlens.application.exploration.port.out;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import java.nio.file.Path;

/**
 * Starts a development environment on this computer so that it shows a source file at a line.
 */
public interface IdeLauncherPort {

    /**
     * Opens a file in a development environment; returns once the program is started.
     *
     * @param program the program of the environment
     * @param ide     which environment it is, for its options
     * @param file    the source file
     * @param line    the line, from 1
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if the program cannot
     *         be started or ends with an error at once
     */
    void open(Path program, Ide ide, Path file, int line);
}
