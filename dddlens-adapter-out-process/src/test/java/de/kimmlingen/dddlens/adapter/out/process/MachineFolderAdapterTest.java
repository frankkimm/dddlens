package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MachineFolderAdapter")
class MachineFolderAdapterTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("sums the caches and empties them, the folder of the caches stays")
    void shouldSumAndClearTheCaches() throws IOException {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        Files.createDirectories(home.cache("bpmn"));
        Files.write(home.cache("bpmn").resolve("a.svg"), new byte[100]);
        Files.createDirectories(home.cache("native/x"));
        Files.write(home.cache("native/x").resolve("lib.so"), new byte[50]);
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "default", null, null, Map.of(), "Linux");

        final MachineFolder described = adapter.describe();
        assertThat(described.home()).isEqualTo(home.root());
        assertThat(described.cacheBytes()).isEqualTo(150);
        assertThat(described.scripts().written()).isEmpty();

        assertThat(adapter.clearCache().cacheBytes()).isZero();
        assertThat(home.cache()).isDirectory().isEmptyDirectory();
    }

    @Test
    @DisplayName("writes the start scripts of the start artifact it was started from and tells how to add bin/ to the "
        + "PATH")
    void shouldWriteTheStartScripts() throws IOException {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        final Path jar = folder.resolve("dist/dddlens-0.4.0.jar");
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "default", jar, null,
            Map.of("PATH", "/usr/bin"), "Linux");

        final StartScripts scripts = adapter.installStartScripts();

        assertThat(scripts.written()).containsExactly(home.bin().resolve("dddlens"), home.bin().resolve("dddlens.cmd"));
        assertThat(Files.readString(home.bin().resolve("dddlens"), StandardCharsets.UTF_8))
            .startsWith("#!/bin/sh").contains("dddlens ui the web UI")
            .contains("allow $DDDLENS_OPTS -jar \"" + jar.toString().replace('\\', '/') + "\" \"$@\"");
        assertThat(Files.readString(home.bin().resolve("dddlens.cmd"), StandardCharsets.UTF_8))
            .contains("allow %DDDLENS_OPTS% -jar \"" + jar + "\" %*");
        assertThat(scripts.onPath()).isFalse();
        assertThat(scripts.pathHint()).isEqualTo("export PATH=\"" + home.bin() + ":$PATH\"   # e.g. in ~/.profile");
    }

    @Test
    @DisplayName("removes the start scripts of the web UI that dddlens wrote earlier and leaves foreign files alone")
    void shouldRemoveEarlierScriptsOfDddlensOnly() throws IOException {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        Files.createDirectories(home.bin());
        Files.writeString(home.bin().resolve("dddlens-ui"), "#!/bin/sh\n# Starts dddlens-ui, written by dddlens into the"
            + " central folder. Further JVM options in DDDLENS_OPTS.\nexec java -jar dddlens-ui-0.3.0.jar \"$@\"\n",
            StandardCharsets.UTF_8);
        Files.writeString(home.bin().resolve("dddlens-ui.cmd"), "@echo off\r\nrem my own start of the web UI\r\n",
            StandardCharsets.UTF_8);
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "default", folder.resolve(
            "dist/dddlens-0.4.0.jar"), null, Map.of(), "Linux");

        final StartScripts scripts = adapter.installStartScripts();

        assertThat(scripts.removed()).containsExactly(home.bin().resolve("dddlens-ui"));
        assertThat(home.bin().resolve("dddlens-ui")).doesNotExist();
        assertThat(home.bin().resolve("dddlens-ui.cmd")).exists();
        assertThat(adapter.installStartScripts().removed()).isEmpty();
        assertThat(adapter.describe().scripts().removed()).isEmpty();
    }

    @Test
    @DisplayName("passes the bundled repository of the offline archive on, finds bin/ on the PATH and gives the hint "
        + "of Windows")
    void shouldPassTheBundledRepositoryAndFindThePath() throws IOException {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        final Path jar = folder.resolve("dddlens-0.4.0/dddlens-0.4.0.jar");
        final Path bundled = folder.resolve("dddlens-0.4.0/repository");
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "environment", jar, bundled,
            Map.of("Path", "C:\\Windows" + File.pathSeparator + home.bin()), "Windows 11");

        final StartScripts scripts = adapter.installStartScripts();

        assertThat(scripts.written()).extracting(path -> path.getFileName().toString())
            .containsExactly("dddlens", "dddlens.cmd");
        assertThat(Files.readString(home.bin().resolve("dddlens"), StandardCharsets.UTF_8))
            .contains("\"-Ddddlens.repository.bundled=" + bundled.toString().replace('\\', '/') + "\" $DDDLENS_OPTS");
        assertThat(Files.readString(home.bin().resolve("dddlens.cmd"), StandardCharsets.UTF_8))
            .contains("\"-Ddddlens.repository.bundled=" + bundled + "\" %DDDLENS_OPTS%");
        assertThat(scripts.onPath()).isTrue();
        assertThat(scripts.pathHint()).startsWith("setx PATH \"%PATH%;");
    }

    @Test
    @DisplayName("writes nothing when the process was not started from the start artifact")
    void shouldWriteNothingWithoutTheStartArtifact() {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));

        assertThat(new MachineFolderAdapter(home, "default", null, null, Map.of(), "Linux")
            .installStartScripts().written()).isEmpty();
        assertThat(home.bin()).doesNotExist();
        assertThat(MachineFolderAdapter.path(" ")).isNull();
        assertThat(MachineFolderAdapter.path("x.jar")).isAbsolute();
    }

    @Test
    @DisplayName("tells what named the central folder")
    void shouldTellTheOrigin() {
        assertThat(MachineFolderAdapter.origin("/a", Map.of(), "/a")).isEqualTo("settings");
        assertThat(MachineFolderAdapter.origin("/a", Map.of(DddlensHome.VARIABLE, "/b"), "/a")).isEqualTo("property");
        assertThat(MachineFolderAdapter.origin("/a", Map.of(), null)).isEqualTo("property");
        assertThat(MachineFolderAdapter.origin(null, Map.of(DddlensHome.VARIABLE, "/b"), null))
            .isEqualTo("environment");
        assertThat(MachineFolderAdapter.origin(" ", Map.of(), null)).isEqualTo("default");
    }

    @Test
    @DisplayName("names the local Maven repository of the system property, else the one of Maven")
    void shouldNameTheMavenRepository() {
        assertThat(MachineFolderAdapter.mavenRepository(null, "/home/u")).isEqualTo(Path.of("/home/u", ".m2",
            "repository"));
        assertThat(MachineFolderAdapter.mavenRepository(folder.toString(), "/home/u"))
            .isEqualTo(folder.toAbsolutePath().normalize());
    }
}
