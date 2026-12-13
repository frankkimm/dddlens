package de.kimmlingen.dddlens.adapter.out.yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceCommand;
import de.kimmlingen.dddlens.application.recording.model.ProcessSourceResult;
import de.kimmlingen.dddlens.application.recording.service.ProcessSourceService;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Sources of process models from the web UI into the workspace file")
class ProcessSourceServiceTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: returns
            directory: sources/returns
        """;

    @TempDir
    private Path folder;

    private Path file;
    private ProcessSourceService service;

    @BeforeEach
    void open() throws IOException {
        Files.createDirectories(folder.resolve("sources/returns"));
        file = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(file, WORKSPACE, StandardCharsets.UTF_8);
        final TextFilePort files = new TextFilePort() {
            @Override
            public Optional<String> read(final Path path) {
                return Optional.empty();
            }

            @Override
            public List<Path> write(final Path directory, final List<Document> documents) {
                return List.of();
            }
        };
        final WorkspaceSnapshotService snapshots = new WorkspaceSnapshotService(new YamlWorkspaceAdapter(), files,
            (json, label) -> null, (json, label) -> null, new RunRecordPort() {
                @Override
                public List<RunRecord> read(final Path directory) {
                    return List.of();
                }

                @Override
                public void write(final Path directory, final List<RunRecord> records) {
                    // nothing recorded here
                }
            });
        snapshots.open(file);
        service = new ProcessSourceService(snapshots, new YamlWorkspaceEditAdapter());
    }

    @Test
    @DisplayName("adds a folder, a repository and an artifact once each and reads the file again")
    void shouldAddSources() throws IOException {
        service.add(new ProcessSourceCommand("returns", "models", null, null, null, null));
        service.add(new ProcessSourceCommand("returns", " models ", null, null, null, null));
        service.add(new ProcessSourceCommand("returns", null, "https://git.example.com/models.git", "v2", "bpmn",
            null));
        final ProcessSourceResult result = service.add(new ProcessSourceCommand("returns", null, null, null, null,
            "com.example:models:1.0.0"));

        assertThat(result.application()).isEqualTo("returns");
        assertThat(result.sources()).hasSize(3);
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).contains("processes: [models, ")
            .contains("\"url\":\"https://git.example.com/models.git\"").contains("\"tag\":\"v2\"")
            .contains("\"directory\":\"bpmn\"").contains("\"artifact\":\"com.example:models:1.0.0\"");
    }

    @Test
    @DisplayName("rejects an unknown application and a source of no or of several forms")
    void shouldRejectWrongInput() {
        assertThatThrownBy(() -> service.add(new ProcessSourceCommand("other", "models", null, null, null, null)))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> new ProcessSourceCommand("returns", " ", null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessSourceCommand("returns", "models", null, null, null, "a:b:1"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessSourceCommand("returns", "models", null, "v2", null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
