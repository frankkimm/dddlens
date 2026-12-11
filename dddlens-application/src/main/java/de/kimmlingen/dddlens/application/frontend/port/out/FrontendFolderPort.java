package de.kimmlingen.dddlens.application.frontend.port.out;

import de.kimmlingen.dddlens.domain.frontend.FrontendDetection;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Looks at project folders for what a frontend entry of the workspace needs: the frontend itself and the HTTP ports
 * of the backends.
 */
public interface FrontendFolderPort {

    /**
     * Reads what the folder shows of a frontend: its framework from {@code package.json}, the scripts there and the
     * entries of its proxy configuration.
     *
     * @param directory the project folder
     * @return the folder; empty if it holds no frontend
     */
    Optional<FrontendDetection.Folder> frontend(Path directory);

    /**
     * Reads the HTTP port of a backend from its configuration, e.g. {@code quarkus.http.port} or
     * {@code server.port}, the one of the development profile first.
     *
     * @param directory the project folder
     * @return the port; empty if no configuration names one
     */
    OptionalInt httpPort(Path directory);

    /**
     * Finds the folders below a folder that hold a frontend of a known framework, without the folders of
     * dependencies and build results ({@code node_modules}, {@code target}, {@code build}, {@code .git}).
     *
     * @param directory the folder to search
     * @return the folders of frontends, sorted; empty if there is none or the folder does not exist
     */
    List<Path> frontendFolders(Path directory);
}
