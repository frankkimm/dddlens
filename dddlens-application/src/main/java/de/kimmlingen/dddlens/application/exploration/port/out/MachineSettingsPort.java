package de.kimmlingen.dddlens.application.exploration.port.out;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Keeps the settings of dddlens for this computer, e.g. in the folder of the user, and applies them to the running
 * process.
 */
public interface MachineSettingsPort {

    /**
     * Reads the settings.
     *
     * @return the settings; {@link MachineSettings#NONE} if there are none
     */
    MachineSettings read();

    /**
     * Writes the settings and applies them, so that the next image uses them.
     *
     * @param settings the settings
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if they cannot be written
     */
    void write(MachineSettings settings);

    /**
     * Tells which Graphviz program large diagrams are laid out with now: the one set, else the one on the path or at
     * the usual places.
     *
     * @return the program; empty if there is none
     */
    Optional<Path> graphvizDot();

    /**
     * Tells which program opens files in a development environment: the one set, else the one on the path or at
     * the usual places of its installers.
     *
     * @param ide the environment
     * @return the program; empty if there is none
     */
    Optional<Path> program(Ide ide);

    /**
     * Names where the settings are kept.
     *
     * @return the file
     */
    Path location();
}
