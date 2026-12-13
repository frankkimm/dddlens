package de.kimmlingen.dddlens.application.deployment.port.out;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Fetches the states of the repositories deliveries name and reads their files.
 */
public interface DeploymentSourcesPort {

    /**
     * Makes sure that a copy of a repository is at a branch, tag or commit.
     *
     * @param repository address or local path
     * @param ref        branch, tag or commit
     * @param checkouts  folder for copies
     * @param fetch      {@code false} to use existing copies only
     * @param timeout    time limit of fetching
     * @return the copy, or why there is none
     */
    FetchedState fetch(String repository, String ref, Path checkouts, boolean fetch, Duration timeout);

    /**
     * Reads the files that may hold definitions of deliveries below folders or files of a copy, with all their
     * subfolders.
     *
     * @param directory the copy
     * @param paths     folders or files relative to the copy; empty for the whole copy
     * @return the YAML files with their paths relative to the copy, sorted by path
     */
    List<DefinitionFiles.File> files(Path directory, List<String> paths);

    /**
     * Reads a text file.
     *
     * @param file the file
     * @return its text, if it exists
     */
    Optional<String> read(Path file);
}
