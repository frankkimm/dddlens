package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Path;

/**
 * Writes the report of the system overview: participants, connections with their source, relationships with their
 * kind and its origin, and findings.
 */
public interface SystemReportPort {

    /**
     * Writes into the output directory of the system.
     *
     * @param system   the system
     * @param settings settings with output directory and language
     * @return the written report
     */
    Path write(SystemModel system, SystemSettings settings);
}
