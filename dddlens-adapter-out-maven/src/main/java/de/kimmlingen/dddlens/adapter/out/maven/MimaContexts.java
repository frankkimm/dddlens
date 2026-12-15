package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import eu.maveniverse.maven.mima.context.ContextOverrides;
import java.nio.file.Path;
import java.util.Map;

/**
 * Settings of MIMA contexts shared by the adapters that resolve artifacts and read projects.
 */
final class MimaContexts {

    /** System property with a bundled, read-only Maven repository, set by the start scripts of the offline archive. */
    static final String BUNDLED_PROPERTY = "dddlens.repository.bundled";

    /** Configuration property of the Maven resolver with the read-only tail of the local repository. */
    static final String TAIL = "maven.repo.local.tail";

    private MimaContexts() {
    }

    /**
     * Overrides of a context: the settings of the user, optionally another local repository or settings file.
     *
     * @param repository local repository and settings file, each optional
     * @return the overrides
     */
    static ContextOverrides overrides(final RepositorySettings repository) {
        return overrides(repository, System.getProperty(BUNDLED_PROPERTY), System.getProperty(TAIL));
    }

    /**
     * Overrides of a context with a bundled repository: the offline archive and the command line in the image start
     * dddlens with the repository they bring ({@value #BUNDLED_PROPERTY}). It joins the local repository as its
     * read-only tail ({@value #TAIL}), before a tail the start gives, so that the renderers and the native libraries of
     * Helm resolve from it without network access, even with a mirror for everything in the Maven settings; nothing
     * of it is copied into the local repository.
     *
     * @param repository local repository and settings file, each optional
     * @param bundled    the bundled repository, or {@code null}
     * @param tail       the tail of the local repository the start gives, or {@code null}
     * @return the overrides
     */
    static ContextOverrides overrides(final RepositorySettings repository, final String bundled, final String tail) {
        final ContextOverrides.Builder builder = ContextOverrides.create().withUserSettings(true);
        if (repository.localRepository() != null) {
            builder.withLocalRepositoryOverride(repository.localRepository().toAbsolutePath());
        }
        if (repository.settings() != null) {
            builder.withUserSettingsXmlOverride(repository.settings().toAbsolutePath());
        }
        if (bundled != null && !bundled.isBlank()) {
            final String chain = Path.of(bundled.strip()).toAbsolutePath().normalize()
                + (tail == null || tail.isBlank() ? "" : "," + tail.strip());
            builder.userProperties(Map.of(TAIL, chain));
        }
        return builder.build();
    }

    /**
     * Message of the innermost cause, which names the actual problem of a resolution.
     *
     * @param e the exception
     * @return its message, or the simple class name if there is none
     */
    static String rootMessage(final Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
