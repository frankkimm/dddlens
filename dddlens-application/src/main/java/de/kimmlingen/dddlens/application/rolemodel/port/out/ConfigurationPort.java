package de.kimmlingen.dddlens.application.rolemodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import java.nio.file.Path;

/**
 * Reads the project configuration.
 */
public interface ConfigurationPort {

    /**
     * Loads and validates the configuration.
     *
     * @param file configuration file
     * @return the configuration
     * @throws de.kimmlingen.dddlens.application.error.DddlensException if the file is missing or invalid
     */
    DddlensConfiguration load(Path file);
}
