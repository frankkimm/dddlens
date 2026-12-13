package de.kimmlingen.dddlens.application.exploration.port.out;

import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;

/**
 * The central folder of dddlens on this computer: its caches and the start scripts in {@code bin/}.
 */
public interface MachineFolderPort {

    /**
     * Describes the folder as the running process uses it.
     *
     * @return the folder with the size of its caches
     */
    MachineFolder describe();

    /**
     * Empties the folder of the caches; what dddlens needs is fetched again.
     *
     * @return the folder afterwards
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if it cannot be emptied
     */
    MachineFolder clearCache();

    /**
     * Writes the start scripts of the programs the running process knows (the command line, the web UI) into
     * {@code bin/}, as shell script and as batch file.
     *
     * @return the scripts and the hint for the {@code PATH}
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if they cannot be written
     */
    StartScripts installStartScripts();
}
