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

    @Test
    @DisplayName("hängt ein mitgeliefertes Repository schreibgeschützt hinter das lokale, vor einem Ende des Starts")
    void shouldChainTheBundledRepository() {
        final Path bundled = folder.resolve("bundled");
        final RepositorySettings settings = new RepositorySettings(folder.resolve("local"), null);

        assertThat(MimaContexts.overrides(settings, bundled.toString(), "/other/tail").getUserProperties())
            .containsEntry(MimaContexts.TAIL, bundled.toAbsolutePath().normalize() + ",/other/tail");
        assertThat(MimaContexts.overrides(settings, bundled.toString(), null).getUserProperties())
            .containsEntry(MimaContexts.TAIL, bundled.toAbsolutePath().normalize().toString());
        assertThat(MimaContexts.overrides(settings, " ", null).getUserProperties())
            .doesNotContainKey(MimaContexts.TAIL);
        try (Context context = Runtimes.INSTANCE.getRuntime().create(MimaContexts.overrides(settings,
            bundled.toString(), null))) {
            assertThat(context.repositorySystemSession().getLocalRepositoryManager().getClass().getSimpleName())
                .isEqualTo("ChainedLocalRepositoryManager");
            assertThat(context.repositorySystemSession().getLocalRepository().getBasedir().toPath())
                .isEqualTo(folder.resolve("local").toAbsolutePath());
        }
    }

    private static Path localRepository(final RepositorySettings settings) {
        try (Context context = Runtimes.INSTANCE.getRuntime().create(MimaContexts.overrides(settings))) {
            return context.repositorySystemSession().getLocalRepository().getBasedir().toPath().toAbsolutePath();
        }
    }
}
