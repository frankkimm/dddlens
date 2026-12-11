package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Path;

/**
 * Writes the machine-readable export of the system overview.
 */
public interface SystemExportPort {

    /**
     * Writes into the output directory of the system.
     *
     * @param system   the system
     * @param settings settings with output directory and language
     * @return the written file
     */
    Path write(SystemModel system, SystemSettings settings);
}
