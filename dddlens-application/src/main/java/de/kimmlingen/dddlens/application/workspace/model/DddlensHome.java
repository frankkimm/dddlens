package de.kimmlingen.dddlens.application.workspace.model;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;

/**
 * The central folder of dddlens on this computer, for all workspaces: settings, logs, start scripts in {@code bin/}
 * and everything dddlens fetches or caches in {@code cache/}. The default is {@code ~/.dddlens}; the environment
 * variable {@value #VARIABLE} or the system property {@value #PROPERTY} moves all of it, in a container e.g. onto a
 * volume.
 *
 * @param root the folder
 */
public record DddlensHome(Path root) {

    /** System property with the folder; it goes before the environment variable. */
    public static final String PROPERTY = "dddlens.home";

    /** Environment variable with the folder. */
    public static final String VARIABLE = "DDDLENS_HOME";

    /** Name of the folder in the folder of the user when nothing else is set. */
    public static final String DEFAULT_NAME = ".dddlens";

    /**
     * Checks the folder and makes it absolute.
     *
     * @param root the folder
     */
    public DddlensHome {
        root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
    }

    /**
     * The folder of the running process: the system property, else the environment variable, else
     * {@code ~/.dddlens}.
     *
     * @return the folder
     */
    public static DddlensHome current() {
        return of(System.getProperty(PROPERTY), System.getenv(), System.getProperty("user.home", ""));
    }

    /**
     * The folder for given values.
     *
     * @param property    value of the system property or {@code null}
     * @param environment environment variables
     * @param userHome    folder of the user
     * @return the folder
     */
    public static DddlensHome of(final String property, final Map<String, String> environment, final String userHome) {
        if (property != null && !property.isBlank()) {
            return new DddlensHome(Path.of(property.strip()));
        }
        final String variable = environment.get(VARIABLE);
        if (variable != null && !variable.isBlank()) {
            return new DddlensHome(Path.of(variable.strip()));
        }
        return new DddlensHome(Path.of(userHome, DEFAULT_NAME));
    }

    /**
     * The file with the settings for this computer.
     *
     * @return {@code settings.yaml}
     */
    public Path settings() {
        return root.resolve("settings.yaml");
    }

    /**
     * The folder of the logs.
     *
     * @return {@code logs/}
     */
    public Path logs() {
        return root.resolve("logs");
    }

    /**
     * The folder of the start scripts, to be added to the {@code PATH}.
     *
     * @return {@code bin/}
     */
    public Path bin() {
        return root.resolve("bin");
    }

    /**
     * The folder of all caches; clearing the cache empties it.
     *
     * @return {@code cache/}
     */
    public Path cache() {
        return root.resolve("cache");
    }

    /**
     * One cache in the folder of the caches.
     *
     * @param name name of the cache, e.g. {@code bpmn}
     * @return the folder
     */
    public Path cache(final String name) {
        return cache().resolve(name);
    }

    /**
     * The folder for temporary files that may outlast a restart, e.g. on the volume of a container.
     *
     * @return {@code tmp/}
     */
    public Path temp() {
        return root.resolve("tmp");
    }
}
