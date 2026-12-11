package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import eu.maveniverse.maven.mima.context.ContextOverrides;

/**
 * Settings of MIMA contexts shared by the adapters that resolve artifacts and read projects.
 */
final class MimaContexts {

    private MimaContexts() {
    }

    /**
     * Overrides of a context: the settings of the user, optionally another local repository or settings file.
     *
     * @param repository local repository and settings file, each optional
     * @return the overrides
     */
    static ContextOverrides overrides(final RepositorySettings repository) {
        final ContextOverrides.Builder builder = ContextOverrides.create().withUserSettings(true);
        if (repository.localRepository() != null) {
            builder.withLocalRepositoryOverride(repository.localRepository().toAbsolutePath());
        }
        if (repository.settings() != null) {
            builder.withUserSettingsXmlOverride(repository.settings().toAbsolutePath());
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
