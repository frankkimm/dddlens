package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UserSettingsAdapter")
class UserSettingsAdapterTest {

    @TempDir
    private Path folder;

    @AfterEach
    void clear() {
        System.clearProperty(UserSettingsAdapter.GRAPHVIZ_PROPERTY);
    }

    @Test
    @DisplayName("writes, reads and applies the Graphviz program, also with spaces and backslashes in the path")
    void shouldKeepTheGraphvizProgram() throws IOException {
        final Path file = folder.resolve(".dddlens/settings.yaml");
        final Path dot = Files.createFile(folder.resolve("dot mit Leerzeichen.exe"));
        final UserSettingsAdapter adapter = new UserSettingsAdapter(file, Map.of(), "Windows 11");

        assertThat(adapter.read()).isEqualTo(MachineSettings.NONE);
        adapter.write(new MachineSettings(dot.toString()));

        assertThat(adapter.location()).isEqualTo(file);
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).contains("graphvizDot: \"");
        assertThat(adapter.read().graphvizDot()).isEqualTo(dot.toString());
        assertThat(System.getProperty(UserSettingsAdapter.GRAPHVIZ_PROPERTY)).isEqualTo(dot.toString());
        assertThat(adapter.graphvizDot()).contains(dot);

        adapter.write(MachineSettings.NONE);
        assertThat(adapter.read()).isEqualTo(MachineSettings.NONE);
        assertThat(System.getProperty(UserSettingsAdapter.GRAPHVIZ_PROPERTY)).isNull();
    }

    @Test
    @DisplayName("keeps the local Maven repository and the central folder beside the programs")
    void shouldKeepTheMavenRepositoryAndTheCentralFolder() throws IOException {
        final Path file = folder.resolve(".dddlens/settings.yaml");
        final UserSettingsAdapter adapter = new UserSettingsAdapter(file, Map.of(), "Linux");

        adapter.write(MachineSettings.NONE.withMavenRepository("/data/m2").withHome("/data/dddlens"));

        assertThat(Files.readString(file, StandardCharsets.UTF_8)).contains("mavenRepository: \"/data/m2\"",
            "home: \"/data/dddlens\"");
        assertThat(adapter.read()).isEqualTo(new MachineSettings(null, null, null, "/data/m2", "/data/dddlens"));
        if (System.getProperty("maven.repo.local") == null) {
            assertThat(System.getProperty(UserSettingsAdapter.MAVEN_PROPERTY)).isNull();
        }
        adapter.write(adapter.read().withMavenRepository("").withHome(" "));
        assertThat(adapter.read()).isEqualTo(MachineSettings.NONE);
    }

    @Test
    @DisplayName("unpacks the native libraries below the cache of the central folder, unless the start names a place")
    void shouldPrepareTheCachesAtTheStart() {
        final String home = System.getProperty("dddlens.home");
        final String jna = System.getProperty("jna.tmpdir");
        final String polyglot = System.getProperty("polyglot.engine.userResourceCache");
        final String temp = System.getProperty("java.io.tmpdir");
        try {
            System.setProperty("dddlens.home", folder.toString());
            System.clearProperty("jna.tmpdir");
            System.setProperty("polyglot.engine.userResourceCache", "given");
            // the leftovers of the folder of this test only, not of the computer
            System.setProperty("java.io.tmpdir", folder.toString());

            UserSettingsAdapter.applyAtStart();

            assertThat(System.getProperty("jna.tmpdir")).isEqualTo(folder.resolve("cache/native").toString());
            assertThat(folder.resolve("cache/native")).isDirectory();
            assertThat(System.getProperty("polyglot.engine.userResourceCache")).isEqualTo("given");
        } finally {
            restore("dddlens.home", home);
            restore("jna.tmpdir", jna);
            restore("polyglot.engine.userResourceCache", polyglot);
            restore("java.io.tmpdir", temp);
        }
    }

    private static void restore(final String property, final String value) {
        if (value == null) {
            System.clearProperty(property);
        } else {
            System.setProperty(property, value);
        }
    }

    @Test
    @DisplayName("looks for dot on the path when none is set")
    void shouldFindDotOnThePath() throws IOException {
        final Path dot = Files.createFile(folder.resolve("dot"));

        assertThat(UserSettingsAdapter.find(Map.of("PATH", folder.toString()), "linux")).contains(dot);
        assertThat(new UserSettingsAdapter(folder.resolve("settings.yaml"), Map.of("PATH", folder.toString()),
            "Linux").graphvizDot()).contains(dot);
    }

    @Test
    @DisplayName("keeps the programs of the development environments beside the Graphviz program")
    void shouldKeepTheProgramsOfTheDevelopmentEnvironments() throws IOException {
        final Path file = folder.resolve(".dddlens/settings.yaml");
        final Path idea = Files.createFile(folder.resolve("idea64.exe"));
        final UserSettingsAdapter adapter = new UserSettingsAdapter(file, Map.of(), "Windows 11");

        adapter.write(new MachineSettings("C:\\dot.exe", idea.toString(), null));

        assertThat(adapter.read()).isEqualTo(new MachineSettings("C:\\dot.exe", idea.toString(), null));
        assertThat(adapter.read().program(Ide.INTELLIJ)).isEqualTo(idea.toString());
        assertThat(adapter.program(Ide.INTELLIJ)).contains(idea);
        assertThat(adapter.read().withProgram(Ide.VSCODE, "code").vscode()).isEqualTo("code");
    }

    @Test
    @DisplayName("looks for IntelliJ and VS Code on the path, in the scripts of the Toolbox and in their folders")
    void shouldFindTheDevelopmentEnvironments() throws IOException {
        final Path bin = Files.createDirectories(folder.resolve("bin"));
        final Path script = Files.createFile(bin.resolve("idea.cmd"));
        final Path toolbox = Files.createDirectories(folder.resolve("local/JetBrains/Toolbox/scripts"));
        final Path idea = Files.createFile(toolbox.resolve("idea64.exe"));
        final Path code = Files.createDirectories(folder.resolve("local/Programs/Microsoft VS Code/bin"));
        final Path vscode = Files.createFile(code.resolve("code.cmd"));
        final Map<String, String> windows = Map.of("PATH", bin.toString(), "LOCALAPPDATA",
            folder.resolve("local").toString(), "USERPROFILE", folder.toString());

        assertThat(UserSettingsAdapter.find(Ide.INTELLIJ, windows, "windows 11")).contains(script);
        assertThat(UserSettingsAdapter.find(Ide.INTELLIJ, Map.of("LOCALAPPDATA", folder.resolve("local").toString(),
            "USERPROFILE", folder.toString()), "windows 11")).contains(idea);
        assertThat(UserSettingsAdapter.find(Ide.VSCODE, windows, "windows 11")).contains(vscode);
    }
}
