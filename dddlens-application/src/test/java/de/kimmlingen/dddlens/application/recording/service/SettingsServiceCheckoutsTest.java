package de.kimmlingen.dddlens.application.recording.service;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SettingsService – Ordner der Kopien")
class SettingsServiceCheckoutsTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("schreibt einen Ordner im Workspace relativ, einen anderen absolut und die Vorgabe gar nicht")
    void shouldWriteTheFolderRelativeOrAbsolute() {
        final Path file = folder.resolve("docs").resolve("dddlens-workspace.yaml");
        final Path outside = folder.resolve("kopien");

        assertThat(SettingsService.checkouts(file, folder.resolve("docs/.cache/copies").toString()))
            .isEqualTo(".cache/copies");
        assertThat(SettingsService.checkouts(file, "sub/../copies")).isEqualTo("copies");
        assertThat(SettingsService.checkouts(file, outside.toString()))
            .isEqualTo(outside.toAbsolutePath().normalize().toString().replace('\\', '/'));
        assertThat(SettingsService.checkouts(file, ".dddlens/repositories")).isNull();
        assertThat(SettingsService.checkouts(file, "  ")).isNull();
    }
}
