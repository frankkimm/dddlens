package de.kimmlingen.dddlens.launcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The launcher: distribution of the arguments, class path cache with its check at the start, messages and exit
 * codes; the resolution and the start are recorded.
 */
@DisplayName("Launcher of dddlens")
class LauncherTest {

    @TempDir
    private Path folder;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private final List<String> started = new ArrayList<>();

    private final List<String> resolved = new ArrayList<>();

    /** Whether the recorded resolution fails, as without network. */
    private boolean offline;

    /** The origin the recorded resolution names. */
    private String origin = "local m2; bundled none";

    @AfterEach
    void clearProperty() {
        System.clearProperty(Launcher.JAR_PROPERTY);
    }

    /** A resolution that writes a jar per mode into a folder and records each call. */
    private final Resolution resolution = new Resolution() {

        @Override
        public List<Path> resolve(final String coordinate) throws LauncherException {
            resolved.add(coordinate);
            if (offline) {
                throw new LauncherException(LauncherException.FAILED, "missing " + coordinate + " in company (url)",
                    null);
            }
            try {
                final Path jar = Files.createDirectories(folder.resolve("m2"))
                    .resolve(coordinate.replace(':', '_') + ".jar");
                Files.writeString(jar, "jar");
                return List.of(jar, Files.writeString(folder.resolve("m2/lib.jar"), "lib"));
            } catch (final IOException e) {
                throw new LauncherException(LauncherException.FAILED, e.getMessage(), e);
            }
        }

        @Override
        public String origin() {
            return origin;
        }
    };

    private Launcher launcher(final String version, final Path jar) {
        return new Launcher(version, new MachineSettings(folder.resolve("home"), null), resolution,
            (mainClass, classpath, args) -> started.add(mainClass + " " + String.join(" ", args) + " "
                + classpath.size()),
            jar, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private Launcher launcher() {
        return launcher("1.0.0", null);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("shows all commands without arguments and ends with exit code 2")
    void shouldShowTheHelpWithoutArguments() {
        assertThat(launcher().run(new String[0])).isEqualTo(2);

        assertThat(err()).contains("Usage: java -jar dddlens-1.0.0.jar <command> [arguments]")
            .contains("  ui ", "  run ", "  diff ", "  analyze ", "  clean ", "  config ", "  install ", "--help",
                "--version", "settings.xml");
        assertThat(started).isEmpty();
        assertThat(resolved).isEmpty();
    }

    @Test
    @DisplayName("starts the web UI with the arguments after ui and the command line with all arguments")
    void shouldDistributeTheArguments() {
        assertThat(launcher().run(new String[] {"ui", "workspace.yaml", "--run-only"})).isZero();
        assertThat(launcher().run(new String[] {"run", "workspace.yaml"})).isZero();
        assertThat(launcher().run(new String[] {"--version"})).isZero();
        assertThat(launcher().run(new String[] {"unknown"})).isZero();

        assertThat(started).containsExactly(
            "de.kimmlingen.dddlens.adapter.in.web.UiMain workspace.yaml --run-only 2",
            "de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand run workspace.yaml 2",
            "de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand --version 2",
            "de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand unknown 2");
        assertThat(Mode.of("ui")).isEqualTo(Mode.UI);
        assertThat(Mode.of("UI")).isEqualTo(Mode.CLI);
    }

    @Test
    @DisplayName("resolves at the first start, remembers the class path and starts later from it")
    void shouldRememberTheClasspath() {
        launcher().run(new String[] {"ui"});
        launcher().run(new String[] {"ui"});
        launcher().run(new String[] {"run"});

        assertThat(resolved).containsExactly("de.kimmlingen.dddlens:dddlens-ui:1.0.0",
            "de.kimmlingen.dddlens:dddlens-cli:1.0.0");
        assertThat(folder.resolve("home/launcher/1.0.0/ui.classpath")).isRegularFile();
        assertThat(folder.resolve("home/launcher/1.0.0/cli.classpath")).isRegularFile();
    }

    @Test
    @DisplayName("resolves a SNAPSHOT version at every start and remembers nothing")
    void shouldNotRememberASnapshot() {
        launcher("1.1.0-SNAPSHOT", null).run(new String[] {"ui"});
        launcher("1.1.0-SNAPSHOT", null).run(new String[] {"ui"});

        assertThat(resolved).hasSize(2);
        assertThat(folder.resolve("home/launcher/1.1.0-SNAPSHOT")).doesNotExist();
    }

    @Test
    @DisplayName("resolves anew when the class path was remembered from other repositories")
    void shouldResolveForOtherRepositories() {
        launcher().run(new String[] {"ui"});
        origin = "local elsewhere; bundled none";
        launcher().run(new String[] {"ui"});

        assertThat(resolved).hasSize(2);
    }

    @Test
    @DisplayName("resolves once more when a remembered jar is gone, and starts")
    void shouldResolveOnceMoreForAMissingJar() throws IOException {
        launcher().run(new String[] {"ui"});
        Files.delete(folder.resolve("m2/lib.jar"));

        assertThat(launcher().run(new String[] {"ui"})).isZero();

        assertThat(resolved).hasSize(2);
        assertThat(started).hasSize(2);
        assertThat(folder.resolve("m2/lib.jar")).isRegularFile();
    }

    @Test
    @DisplayName("ends with exit code 1, the missing jar and the offline archive when it cannot resolve again, without "
        + "trying twice")
    void shouldNameTheMissingJarWithoutNetwork() throws IOException {
        launcher().run(new String[] {"run"});
        Files.delete(folder.resolve("m2/lib.jar"));
        offline = true;

        assertThat(launcher().run(new String[] {"run"})).isEqualTo(1);

        assertThat(resolved).hasSize(2);
        assertThat(started).hasSize(1);
        assertThat(err()).contains("dddlens misses 1 of its libraries, e.g. " + folder.resolve("m2/lib.jar"))
            .contains("missing de.kimmlingen.dddlens:dddlens-cli:1.0.0 in company (url)")
            .contains("dddlens-1.0.0-full.zip");
    }

    @Test
    @DisplayName("ends with exit code 1, the coordinate and the offline archive when the first start cannot resolve")
    void shouldNameTheCoordinateAtTheFirstStart() {
        offline = true;

        assertThat(launcher().run(new String[] {"ui"})).isEqualTo(1);

        assertThat(err()).contains("missing de.kimmlingen.dddlens:dddlens-ui:1.0.0 in company (url)",
            "dddlens-1.0.0-full.zip");
        assertThat(started).isEmpty();
    }

    @Test
    @DisplayName("prepares both modes, also for a SNAPSHOT version, without starting one")
    void shouldPrepareBothModes() {
        assertThat(launcher("1.1.0-SNAPSHOT", null).run(new String[] {Launcher.PREPARE})).isZero();

        assertThat(started).isEmpty();
        assertThat(resolved).containsExactly("de.kimmlingen.dddlens:dddlens-ui:1.1.0-SNAPSHOT",
            "de.kimmlingen.dddlens:dddlens-cli:1.1.0-SNAPSHOT");
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("ui: 2 libraries in", "cli: 2 libraries in");
        assertThat(folder.resolve("home/launcher/1.1.0-SNAPSHOT/cli.classpath")).isRegularFile();
    }

    @Test
    @DisplayName("hands its own jar to dddlens for the start scripts")
    void shouldHandOnItsJar() {
        final Path jar = folder.resolve("dddlens-1.0.0.jar");

        launcher("1.0.0", jar).run(new String[] {"install"});

        assertThat(System.getProperty(Launcher.JAR_PROPERTY)).isEqualTo(jar.toString());
    }

    @Test
    @DisplayName("ends with exit code 1 when dddlens fails to start, and goes on when the cache cannot be written")
    void shouldReportAFailedStart() throws IOException {
        Files.writeString(folder.resolve("home"), "a file, not a folder");
        final Launcher failing = new Launcher("1.0.0", new MachineSettings(folder.resolve("home"), null), resolution,
            (mainClass, classpath, args) -> {
                throw new IllegalStateException("broken");
            }, null, new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8));

        assertThat(failing.run(new String[] {"ui"})).isEqualTo(1);

        assertThat(err()).contains("dddlens cannot remember its class path", "dddlens did not start",
            "broken");
    }

    @Test
    @DisplayName("knows the version it was built with")
    void shouldKnowItsVersion() {
        assertThat(Launcher.current().help()).doesNotContain("unknown").contains("dddlens-0.");
    }
}
