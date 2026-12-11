package de.kimmlingen.dddlens.application.workspace.port.out;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Reads the state of a project folder that is a Git repository of its own.
 */
public interface ProjectRevisionPort {

    /**
     * Returns the commit a project folder is at.
     *
     * @param directory the project folder
     * @return the commit and whether there are uncommitted changes; empty if the folder is not the root of a Git
     *         repository, e.g. a folder inside a larger repository
     */
    Optional<Revision> revision(Path directory);

    /**
     * The state of a project.
     *
     * @param commit full commit
     * @param dirty  uncommitted changes exist
     */
    record Revision(String commit, boolean dirty) {
    }
}
