package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import java.nio.file.Path;

/**
 * Reads the modules of a project and resolves its dependencies without building it.
 */
public interface ProjectStructurePort {

    /**
     * Reads the modules of a Maven project from the effective models of its POMs, or of a Gradle build from the
     * text of its settings and build scripts without running Gradle, and resolves the dependencies outside the
     * project; modules of the project are never taken from a repository. For a folder inside a Gradle build the
     * settings, properties and version catalog of that build apply, and its modules are the projects in the folder.
     *
     * @param projectDirectory folder with the root {@code pom.xml}, or with a Gradle build or project
     * @param repository       local repository and settings of the user
     * @return modules and class path
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_PROJECT} if the folder holds
     *         neither a Maven project nor a Gradle build, or a parent POM cannot be resolved
     */
    ProjectStructure read(Path projectDirectory, RepositorySettings repository);
}
