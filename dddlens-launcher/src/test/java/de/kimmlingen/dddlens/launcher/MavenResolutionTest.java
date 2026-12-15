package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Resolution through Maven against a repository in a folder, reached through a mirror for everything as in a
 * company network with a Maven proxy.
 */
@DisplayName("Resolution of the libraries through Maven")
class MavenResolutionTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("resolves the runtime class path through the mirror, with the dependency management of the module")
    void shouldResolveThroughTheMirror() throws IOException, LauncherException {
        final Path remote = TestRepository.write(folder.resolve("remote"), "1.0.0");
        final Path settings = TestRepository.mirrorSettings(folder.resolve("settings.xml"), remote.toUri().toString());
        final Path local = folder.resolve("local");

        final List<Path> jars = new MavenResolution(local, settings, null, null)
            .resolve(Launcher.GROUP + ":dddlens-ui:1.0.0");

        assertThat(jars).extracting(jar -> jar.getFileName().toString())
            .containsExactly("dddlens-ui-1.0.0.jar", "user-1.0.jar", "lib-2.0.jar");
        assertThat(jars).allSatisfy(jar -> assertThat(jar).startsWith(local).isRegularFile());
    }

    @Test
    @DisplayName("names the missing library and the repository asked, without credentials")
    void shouldNameTheMissingLibraryAndTheRepository() throws IOException {
        final Path remote = TestRepository.write(folder.resolve("remote"), "1.0.0");
        Files.delete(remote.resolve("org/example/lib/2.0/lib-2.0.jar"));
        final Path settings = TestRepository.mirrorSettings(folder.resolve("settings.xml"), remote.toUri().toString());

        assertThatThrownBy(() -> new MavenResolution(folder.resolve("local"), settings, null, null)
            .resolve(Launcher.GROUP + ":dddlens-ui:1.0.0"))
            .isInstanceOf(LauncherException.class)
            .hasMessageContaining("dddlens cannot load the libraries of de.kimmlingen.dddlens:dddlens-ui:1.0.0")
            .hasMessageContaining("missing org.example:lib:jar:2.0")
            .hasMessageContaining("company (" + remote.toUri().toString().replaceAll("/$", ""))
            .satisfies(e -> assertThat(((LauncherException) e).exitCode()).isEqualTo(1));
    }

    @Test
    @DisplayName("names a module that no repository has")
    void shouldNameAMissingModule() throws IOException {
        final Path remote = Files.createDirectories(folder.resolve("remote"));
        final Path settings = TestRepository.mirrorSettings(folder.resolve("settings.xml"), remote.toUri().toString());

        assertThatThrownBy(() -> new MavenResolution(folder.resolve("local"), settings, null, null)
            .resolve(Launcher.GROUP + ":dddlens-ui:9.9.9"))
            .isInstanceOf(LauncherException.class)
            .hasMessageContaining("de.kimmlingen.dddlens:dddlens-ui")
            .hasMessageContaining("9.9.9");
    }

    @Test
    @DisplayName("takes everything from a bundled repository without network, even with a mirror for everything, and "
        + "copies nothing into the local repository")
    void shouldTakeTheBundledRepositoryWithoutNetwork() throws IOException, LauncherException {
        final Path bundled = TestRepository.write(folder.resolve("bundled"), "1.0.0");
        final Path settings = TestRepository.mirrorSettings(folder.resolve("settings.xml"),
            "http://127.0.0.1:9/unreachable");
        final Path local = folder.resolve("local");

        final List<Path> jars = new MavenResolution(local, settings, bundled, null)
            .resolve(Launcher.GROUP + ":dddlens-cli:1.0.0");

        assertThat(jars).extracting(jar -> jar.getFileName().toString())
            .containsExactly("dddlens-cli-1.0.0.jar", "user-1.0.jar", "lib-2.0.jar");
        assertThat(jars).allSatisfy(jar -> assertThat(jar).startsWith(bundled));
        assertThat(local.resolve("org/example/lib/2.0/lib-2.0.jar")).doesNotExist();
    }

    @Test
    @DisplayName("puts the bundled repository before a tail the start gives and names both repositories")
    void shouldChainTheTails() {
        final Path bundled = folder.resolve("bundled");

        assertThat(MavenResolution.tail(bundled, "/other/tail")).isEqualTo(bundled.toAbsolutePath().normalize()
            + ",/other/tail");
        assertThat(MavenResolution.tail(null, " ")).isNull();
        assertThat(MavenResolution.tail(null, "/other/tail")).isEqualTo("/other/tail");
        assertThat(new MavenResolution(null, null, null, null).origin())
            .isEqualTo("local of the Maven settings; bundled none");
        assertThat(new MavenResolution(folder, null, bundled, "x").origin())
            .isEqualTo("local " + folder + "; bundled " + bundled.toAbsolutePath().normalize());
    }
}
