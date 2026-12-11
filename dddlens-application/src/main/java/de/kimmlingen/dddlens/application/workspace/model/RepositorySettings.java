package de.kimmlingen.dddlens.application.workspace.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Where artifacts are resolved from. Without values the Maven settings of the user, respectively of the running
 * Maven session, apply.
 *
 * @param localRepository other local repository; {@code null} for the configured one
 * @param settings        other Maven settings file; {@code null} for the user settings
 * @param remotes         addresses of further remote repositories, asked after the configured ones
 */
public record RepositorySettings(Path localRepository, Path settings, List<String> remotes) {

    /** Settings of the user, respectively of the running Maven session. */
    public static final RepositorySettings DEFAULT = new RepositorySettings(null, null);

    /**
     * Copies the further repositories.
     *
     * @param localRepository other local repository; {@code null} for the configured one
     * @param settings        other Maven settings file; {@code null} for the user settings
     * @param remotes         addresses of further remote repositories; {@code null} for none
     */
    public RepositorySettings {
        remotes = remotes == null ? List.of() : List.copyOf(remotes);
    }

    /**
     * Creates the settings without further remote repositories.
     *
     * @param localRepository other local repository; {@code null} for the configured one
     * @param settings        other Maven settings file; {@code null} for the user settings
     */
    public RepositorySettings(final Path localRepository, final Path settings) {
        this(localRepository, settings, null);
    }

    /**
     * Returns these settings with further remote repositories; addresses already named are kept once.
     *
     * @param addresses addresses of the repositories
     * @return the settings
     */
    public RepositorySettings withRemotes(final List<String> addresses) {
        final List<String> all = new ArrayList<>(remotes);
        addresses.stream().filter(address -> !all.contains(address)).forEach(all::add);
        return new RepositorySettings(localRepository, settings, all);
    }
}
