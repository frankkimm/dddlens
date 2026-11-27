package de.kimmlingen.dddlens.application.model;

import java.nio.file.Path;

/**
 * Where artifacts are resolved from. Without values the Maven settings of the user, respectively of the running
 * Maven session, apply.
 *
 * @param localRepository other local repository; {@code null} for the configured one
 * @param settings        other Maven settings file; {@code null} for the user settings
 */
public record RepositorySettings(Path localRepository, Path settings) {

    /** Settings of the user, respectively of the running Maven session. */
    public static final RepositorySettings DEFAULT = new RepositorySettings(null, null);
}
