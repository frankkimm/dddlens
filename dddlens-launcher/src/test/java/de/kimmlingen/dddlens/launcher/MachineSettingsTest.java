package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings of this computer with the precedence of dddlens: system property, environment variable, setting,
 * default.
 */
@DisplayName("Settings of this computer for the launcher")
class MachineSettingsTest {

    @TempDir
    private Path folder;

    private Path user() throws IOException {
        return Files.createDirectories(folder.resolve("user"));
    }

    private void settings(final Path home, final String text) throws IOException {
        Files.createDirectories(home);
        Files.writeString(home.resolve("settings.yaml"), text, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("takes ~/.dddlens and the repository of the Maven settings without anything set")
    void shouldTakeTheDefaults() throws IOException {
        final MachineSettings settings = MachineSettings.of(Map.of(), Map.of(), user().toString());

        assertThat(settings.home()).isEqualTo(user().resolve(".dddlens").toAbsolutePath().normalize());
        assertThat(settings.mavenRepository()).isNull();
    }

    @Test
    @DisplayName("takes the central folder and the repository from settings.yaml in ~/.dddlens")
    void shouldTakeTheSettings() throws IOException {
        final Path elsewhere = folder.resolve("elsewhere");
        settings(user().resolve(".dddlens"), "# Settings of dddlens\ngraphvizDot: \"/usr/bin/dot\"\n"
            + "mavenRepository: \"" + folder.resolve("m2").toString().replace("\\", "\\\\") + "\"\n"
            + "home: \"" + elsewhere.toString().replace("\\", "\\\\") + "\"\n");

        final MachineSettings settings = MachineSettings.of(Map.of(), Map.of(), user().toString());

        assertThat(settings.home()).isEqualTo(elsewhere.toAbsolutePath().normalize());
        assertThat(settings.mavenRepository()).isEqualTo(folder.resolve("m2").toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("lets the environment variable name the central folder and read its settings there")
    void shouldLetTheVariableGoFirst() throws IOException {
        final Path variable = folder.resolve("variable");
        settings(variable, "home: /ignored\nmavenRepository: " + folder.resolve("from-variable") + "\n");
        settings(user().resolve(".dddlens"), "mavenRepository: /not/this/one\n");

        final MachineSettings settings = MachineSettings.of(Map.of(),
            Map.of(MachineSettings.HOME_VARIABLE, variable.toString()), user().toString());

        assertThat(settings.home()).isEqualTo(variable.toAbsolutePath().normalize());
        assertThat(settings.mavenRepository()).isEqualTo(folder.resolve("from-variable").toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("lets the system properties go before variable and settings")
    void shouldLetThePropertiesGoFirst() throws IOException {
        final Path property = folder.resolve("property");
        settings(property, "home: /ignored\nmavenRepository: /ignored\n");

        final MachineSettings settings = MachineSettings.of(Map.of(MachineSettings.HOME_PROPERTY, property.toString(),
            MachineSettings.MAVEN_PROPERTY, folder.resolve("m2").toString()),
            Map.of(MachineSettings.HOME_VARIABLE, folder.resolve("variable").toString()), user().toString());

        assertThat(settings.home()).isEqualTo(property.toAbsolutePath().normalize());
        assertThat(settings.mavenRepository()).isEqualTo(folder.resolve("m2").toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("skips blank values, unknown keys and an unreadable file")
    void shouldSkipWhatDoesNotParse() throws IOException {
        settings(user().resolve(".dddlens"), "home: \"\"\nother: x\nmavenRepository:\n");
        assertThat(MachineSettings.of(Map.of(MachineSettings.HOME_PROPERTY, " "), Map.of(), user().toString()))
            .isEqualTo(new MachineSettings(user().resolve(".dddlens").toAbsolutePath().normalize(), null));

        Files.write(user().resolve(".dddlens/settings.yaml"), new byte[] {'h', 'o', 'm', 'e', ':', ' ', (byte) 0xC3});
        assertThat(MachineSettings.read(user().resolve(".dddlens/settings.yaml"))).isEmpty();
        assertThat(MachineSettings.read(folder.resolve("missing.yaml"))).isEmpty();
    }

    @Test
    @DisplayName("reads the settings of the running process")
    void shouldReadTheRunningProcess() {
        assertThat(MachineSettings.current().home()).isAbsolute();
    }
}
