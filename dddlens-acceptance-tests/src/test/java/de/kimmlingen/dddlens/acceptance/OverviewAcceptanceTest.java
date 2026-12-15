package de.kimmlingen.dddlens.acceptance;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The overview of the README and of the start page stays in one place: the German and dark images and the README
 * sections must be what {@code scripts/Overview.java} derives from the English image and {@code docs/site/overview.tsv}.
 */
@DisplayName("Overview of README and start page")
class OverviewAcceptanceTest {

    @Test
    @DisplayName("keeps the derived images and the README sections up to date")
    void shouldKeepTheOverviewUpToDate() throws Exception {
        final String output = check("scripts/Overview.java");

        assertThat(output).contains("overview is up to date");
    }

    @Test
    @DisplayName("keeps the slim overview images up to date with their source")
    void shouldKeepTheSlimOverviewUpToDate() throws Exception {
        final String output = check("scripts/OverviewSlim.java");

        assertThat(output).contains("slim overview is up to date");
    }

    /**
     * Runs a generator of the overview with {@code --check} in the root of the repository.
     *
     * @param script the generator, relative to the root
     * @return its output; the exit code is checked to be 0
     */
    private static String check(final String script) throws Exception {
        final Path root = Path.of("..").toAbsolutePath().normalize();
        final Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        final Process process = new ProcessBuilder(List.of(java.toString(), script, "--check", "."))
            .directory(root.toFile()).redirectErrorStream(true).start();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).as("finished").isTrue();
        assertThat(process.exitValue()).as(output).isZero();
        return output;
    }
}
