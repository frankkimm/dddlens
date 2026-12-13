package de.kimmlingen.dddlens.adapter.out.maven;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import eu.maveniverse.maven.mima.context.Context;
import eu.maveniverse.maven.mima.context.Runtimes;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Einstellungen der MIMA-Kontexte")
class MimaContextsTest {

    private static final String LOCAL = "maven.repo.local";

    @TempDir
    private Path folder;

    @Test
    @DisplayName("beachtet maven.repo.local wie Maven, eine Angabe des Workspace geht vor")
    void shouldTakeTheLocalRepositoryOfTheSystemProperty() {
        final String before = System.getProperty(LOCAL);
        try {
            System.setProperty(LOCAL, folder.resolve("own").toString());
            assertThat(localRepository(RepositorySettings.DEFAULT)).isEqualTo(folder.resolve("own")
                .toAbsolutePath());
            assertThat(localRepository(new RepositorySettings(folder.resolve("named"), null)))
                .isEqualTo(folder.resolve("named").toAbsolutePath());
        } finally {
            if (before == null) {
                System.clearProperty(LOCAL);
            } else {
                System.setProperty(LOCAL, before);
            }
        }
    }

    private static Path localRepository(final RepositorySettings settings) {
        try (Context context = Runtimes.INSTANCE.getRuntime().create(MimaContexts.overrides(settings))) {
            return context.repositorySystemSession().getLocalRepository().getBasedir().toPath().toAbsolutePath();
        }
    }
}
