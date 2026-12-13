package de.kimmlingen.dddlens.application.workspace.model;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

@DisplayName("DddlensHome")
class DddlensHomeTest {

    @Test
    @DisplayName("takes the system property, else the environment variable, else ~/.dddlens")
    void shouldChooseTheFolder() {
        final Map<String, String> environment = Map.of(DddlensHome.VARIABLE, "/var/lib/dddlens");

        assertThat(DddlensHome.of("/opt/dddlens", environment, "/home/u").root())
            .isEqualTo(Path.of("/opt/dddlens").toAbsolutePath().normalize());
        assertThat(DddlensHome.of(" ", environment, "/home/u").root())
            .isEqualTo(Path.of("/var/lib/dddlens").toAbsolutePath().normalize());
        assertThat(DddlensHome.of(null, Map.of(DddlensHome.VARIABLE, ""), "/home/u").root())
            .isEqualTo(Path.of("/home/u", ".dddlens").toAbsolutePath().normalize());
        assertThat(DddlensHome.current().root()).isAbsolute();
    }

    @Test
    @DisplayName("names its folders for settings, logs, start scripts, caches and temporary files")
    void shouldNameItsFolders() {
        final DddlensHome home = new DddlensHome(Path.of("home"));
        final Path root = Path.of("home").toAbsolutePath().normalize();

        assertThat(home.settings()).isEqualTo(root.resolve("settings.yaml"));
        assertThat(home.logs()).isEqualTo(root.resolve("logs"));
        assertThat(home.bin()).isEqualTo(root.resolve("bin"));
        assertThat(home.cache("bpmn")).isEqualTo(root.resolve("cache").resolve("bpmn"));
        assertThat(home.temp()).isEqualTo(root.resolve("tmp"));
        assertThatNullPointerException().isThrownBy(() -> new DddlensHome(null));
    }
}
