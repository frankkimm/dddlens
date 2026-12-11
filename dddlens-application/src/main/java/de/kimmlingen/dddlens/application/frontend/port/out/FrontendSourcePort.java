package de.kimmlingen.dddlens.application.frontend.port.out;

import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.workspace.HttpWrapper;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Reads a frontend from the sources of its project: routes, components, services, store elements and calls of
 * interfaces. The analysed code is never run.
 */
public interface FrontendSourcePort {

    /**
     * Reads a frontend.
     *
     * @param name      name of the frontend in the workspace
     * @param directory the project directory
     * @param wrappers  classes that wrap HTTP requests
     * @return the frontend; empty if the project is none this reader knows
     */
    Optional<FrontendApplication> read(String name, Path directory, List<HttpWrapper> wrappers);
}
