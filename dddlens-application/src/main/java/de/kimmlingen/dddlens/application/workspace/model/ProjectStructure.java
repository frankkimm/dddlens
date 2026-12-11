package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The modules of a Maven or Gradle project and the resolved dependencies outside the project.
 *
 * @param root       project directory with the root {@code pom.xml}, or the folder of a Gradle build or project
 * @param modules    modules in the order of the POMs or of the Gradle settings
 * @param classpath  resolved archives of dependencies outside the project
 * @param unresolved coordinates of dependencies that could not be resolved
 */
public record ProjectStructure(Path root, List<ProjectModule> modules, List<Path> classpath,
        List<String> unresolved) {

    /**
     * Copies the lists.
     *
     * @param root       directory; required
     * @param modules    modules or {@code null}
     * @param classpath  archives or {@code null}
     * @param unresolved coordinates or {@code null}
     */
    public ProjectStructure {
        Objects.requireNonNull(root, "root");
        modules = modules == null ? List.of() : List.copyOf(modules);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        unresolved = unresolved == null ? List.of() : List.copyOf(unresolved);
    }

    /**
     * Finds the module of an artifact, matched by group and artifact.
     *
     * @param coordinate requested artifact; its version is ignored
     * @return the module, or empty
     */
    public Optional<ProjectModule> module(final ArtifactCoordinate coordinate) {
        return modules.stream().filter(module -> module.coordinate().key().equals(coordinate.key())).findFirst();
    }

    /**
     * Modules with classes of their own to analyse.
     *
     * @return analysable modules in order
     */
    public List<ProjectModule> analysableModules() {
        return modules.stream().filter(ProjectModule::analysable).toList();
    }

    /**
     * Whether a module is left out: it is excluded itself, or it lies in the folder of an excluded module, e.g. below
     * an excluded module that only collects others.
     *
     * @param module   a module of this project
     * @param excludes whether an artifact id is excluded
     * @return {@code true} if the module is left out
     */
    public boolean excluded(final ProjectModule module, final Predicate<String> excludes) {
        final Path folder = module.directory().toAbsolutePath().normalize();
        return modules.stream().filter(candidate -> excludes.test(candidate.coordinate().artifactId()))
            .anyMatch(candidate -> folder.startsWith(candidate.directory().toAbsolutePath().normalize()));
    }
}
