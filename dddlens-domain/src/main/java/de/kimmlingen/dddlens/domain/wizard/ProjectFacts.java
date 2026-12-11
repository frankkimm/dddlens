package de.kimmlingen.dddlens.domain.wizard;

import java.util.List;
import java.util.Objects;

/**
 * What the wizard found out about a project before anything is built: a local folder or a Git repository, and what
 * can be read from it without changing it.
 *
 * @param location     folder or Git URL as the user gave it
 * @param remote       {@code true} for a Git URL
 * @param reachable    folder exists and can be read, or the repository answers
 * @param maven        a {@code pom.xml} is at the root
 * @param classes      every module with sources has compiled classes already
 * @param name         name of the project, e.g. the artifact of the root; {@code null} if unknown
 * @param version      version of the project; {@code null} if unknown
 * @param modules      modules of a Maven or Gradle project, in the order of the build
 * @param configFile   path of a {@code dddlens.yaml} in the project relative to it; {@code null} if there is none
 * @param head         for a repository the commit its default branch points to; {@code null} otherwise
 * @param problem      why the project cannot be used as given; {@code null} if it can
 */
public record ProjectFacts(String location, boolean remote, boolean reachable, boolean maven, boolean classes,
        String name, String version, List<Module> modules, String configFile, String head, String problem) {

    /**
     * Validates and copies the components.
     *
     * @param location   not blank
     * @param remote     any
     * @param reachable  any
     * @param maven      any
     * @param classes    any
     * @param name       any
     * @param version    any
     * @param modules    {@code null} becomes empty
     * @param configFile any
     * @param head       any
     * @param problem    blank becomes {@code null}
     */
    public ProjectFacts {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("location must not be blank");
        }
        modules = modules == null ? List.of() : List.copyOf(modules);
        problem = problem == null || problem.isBlank() ? null : problem;
    }

    /**
     * A module of a Maven project.
     *
     * @param coordinate {@code groupId:artifactId}
     * @param sources    {@code true} if it has Java sources
     * @param packaging  packaging, e.g. {@code jar} or {@code pom}
     */
    public record Module(String coordinate, boolean sources, String packaging) {

        /**
         * Validates the components.
         *
         * @param coordinate not {@code null}
         * @param sources    any
         * @param packaging  {@code null} becomes {@code jar}
         */
        public Module {
            Objects.requireNonNull(coordinate, "coordinate");
            packaging = packaging == null ? "jar" : packaging;
        }

        /**
         * Returns the artifact without group.
         *
         * @return the part after the colon
         */
        public String artifact() {
            return coordinate.substring(coordinate.indexOf(':') + 1);
        }
    }
}
