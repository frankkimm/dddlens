package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.ProjectStructure;
import de.kimmlingen.dddlens.application.model.RepositorySettings;
import java.nio.file.Path;

/**
 * Reads the modules of a project and resolves its dependencies without building it.
 */
public interface ProjectStructurePort {

    /**
     * Reads the modules from the effective models of the POMs and resolves the dependencies outside the project;
     * modules of the project are never taken from a repository.
     *
     * @param projectDirectory folder with the root {@code pom.xml}
     * @param repository       local repository and settings of the user
     * @return modules and class path
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_PROJECT} if the folder holds no
     *         Maven project, holds a Gradle project, or its parent POM cannot be resolved
     */
    ProjectStructure read(Path projectDirectory, RepositorySettings repository);
}
