package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.Ide;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ProcessIdeLauncherAdapter")
class ProcessIdeLauncherAdapterTest {

    @Test
    @DisplayName("gibt IntelliJ die Zeile mit --line und VS Code Datei und Zeile mit --goto")
    void shouldPassFileAndLineAsTheEnvironmentExpects() {
        final Path file = Path.of("src", "Order.java");

        assertThat(ProcessIdeLauncherAdapter.command(Path.of("idea64.exe"), Ide.INTELLIJ, file, 12))
            .containsExactly("idea64.exe", "--line", "12", file.toString());
        assertThat(ProcessIdeLauncherAdapter.command(Path.of("code"), Ide.VSCODE, file, 0))
            .containsExactly("code", "--goto", file + ":1");
    }

    @Test
    @DisplayName("meldet ein Programm, das sich nicht starten lässt")
    void shouldReportAProgramThatCannotBeStarted() {
        assertThatThrownBy(() -> new ProcessIdeLauncherAdapter().open(Path.of("no-such-program-of-dddlens"),
            Ide.INTELLIJ, Path.of("Order.java"), 1))
            .isInstanceOf(DddlensException.class).hasMessageContaining("cannot start");
    }
}
