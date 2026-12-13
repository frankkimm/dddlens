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
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "default", "", Map.of(), "Linux");

        final MachineFolder described = adapter.describe();
        assertThat(described.home()).isEqualTo(home.root());
        assertThat(described.cacheBytes()).isEqualTo(150);
        assertThat(described.scripts().written()).isEmpty();

        assertThat(adapter.clearCache().cacheBytes()).isZero();
        assertThat(home.cache()).isDirectory().isEmptyDirectory();
    }

    @Test
    @DisplayName("writes the start scripts of the archive it was started from and tells how to add bin/ to the PATH")
    void shouldWriteTheStartScripts() throws IOException {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        final Path jar = folder.resolve("dist/dddlens-cli.jar");
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "default", jar + " install",
            Map.of("PATH", "/usr/bin"), "Linux");

        final StartScripts scripts = adapter.installStartScripts();

        assertThat(scripts.written()).containsExactly(home.bin().resolve("dddlens"), home.bin().resolve("dddlens.cmd"));
        assertThat(Files.readString(home.bin().resolve("dddlens"), StandardCharsets.UTF_8))
            .startsWith("#!/bin/sh").contains("-jar \"" + jar.toString().replace('\\', '/') + "\" \"$@\"");
        assertThat(Files.readString(home.bin().resolve("dddlens.cmd"), StandardCharsets.UTF_8))
            .contains("-jar \"" + jar + "\" %*");
        assertThat(scripts.onPath()).isFalse();
        assertThat(scripts.pathHint()).isEqualTo("export PATH=\"" + home.bin() + ":$PATH\"   # e.g. in ~/.profile");
    }

    @Test
    @DisplayName("names the web UI by its archive, finds bin/ on the PATH and gives the hint of Windows")
    void shouldNameTheWebUiAndFindThePath() {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));
        final MachineFolderAdapter adapter = new MachineFolderAdapter(home, "environment",
            folder.resolve("dddlens-ui-0.3.0.jar") + " workspace.yaml",
            Map.of("Path", "C:\\Windows" + File.pathSeparator + home.bin()), "Windows 11");

        final StartScripts scripts = adapter.installStartScripts();

        assertThat(scripts.written()).extracting(path -> path.getFileName().toString())
            .containsExactly("dddlens-ui", "dddlens-ui.cmd");
        assertThat(scripts.onPath()).isTrue();
        assertThat(scripts.pathHint()).startsWith("setx PATH \"%PATH%;");
    }

    @Test
    @DisplayName("writes nothing when the process was not started from an archive of dddlens")
    void shouldWriteNothingWithoutAnArchive() {
        final DddlensHome home = new DddlensHome(folder.resolve("home"));

        assertThat(new MachineFolderAdapter(home, "default", "org.example.Main", Map.of(), "Linux")
            .installStartScripts().written()).isEmpty();
        assertThat(MachineFolderAdapter.archive("other.jar run")).isNull();
        assertThat(home.bin()).doesNotExist();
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
