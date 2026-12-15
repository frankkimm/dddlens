package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The remembered class path per version and mode.
 */
@DisplayName("Class path cache of the launcher")
class ClasspathCacheTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("remembers the jars per version and mode below the central folder and leaves no temporary file")
    void shouldRememberTheJars() throws IOException {
        final ClasspathCache cache = new ClasspathCache(folder, "1.2.3");
        final List<Path> jars = List.of(folder.resolve("a.jar"), folder.resolve("b.jar"));

        cache.write(Mode.UI, "local x", jars);

        assertThat(cache.file(Mode.UI)).isEqualTo(folder.resolve("launcher/1.2.3/ui.classpath")).isRegularFile();
        assertThat(cache.file(Mode.CLI)).isEqualTo(folder.resolve("launcher/1.2.3/cli.classpath")).doesNotExist();
        assertThat(cache.read(Mode.UI, "local x")).contains(jars.stream().map(Path::toAbsolutePath).toList());
        try (var files = Files.list(folder.resolve("launcher/1.2.3"))) {
            assertThat(files.map(file -> file.getFileName().toString())).containsExactly("ui.classpath");
        }
    }

    @Test
    @DisplayName("counts a list from other repositories, an empty and a missing list as no list")
    void shouldIgnoreOtherLists() throws IOException {
        final ClasspathCache cache = new ClasspathCache(folder, "1.2.3");
        cache.write(Mode.CLI, "local x", List.of(folder.resolve("a.jar")));

        assertThat(cache.read(Mode.CLI, "local y")).isEmpty();
        assertThat(cache.read(Mode.UI, "local x")).isEmpty();
        Files.writeString(cache.file(Mode.UI), "", StandardCharsets.UTF_8);
        assertThat(cache.read(Mode.UI, "local x")).isEmpty();
        Files.writeString(cache.file(Mode.UI), "# dddlens class path, resolved from: local x\n\n",
            StandardCharsets.UTF_8);
        assertThat(cache.read(Mode.UI, "local x")).isEmpty();
    }

    @Test
    @DisplayName("finds the jars that are gone")
    void shouldFindTheMissingJars() throws IOException {
        final Path there = Files.writeString(folder.resolve("there.jar"), "x");

        assertThat(ClasspathCache.missing(List.of(there, folder.resolve("gone.jar"))))
            .containsExactly(folder.resolve("gone.jar"));
    }
}
