package de.kimmlingen.dddlens.adapter.out.yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageCommand;
import de.kimmlingen.dddlens.application.correction.model.ProcessMessageResult;
import de.kimmlingen.dddlens.application.correction.service.ProcessMessageService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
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

@DisplayName("Messages of processes from the web UI into the configuration of the application")
class ProcessMessageServiceTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: returns
            directory: sources/returns
        """;

    @TempDir
    private Path folder;

    private Path file;
    private ProcessMessageService service;

    private Path config() throws IOException {
        Files.createDirectories(folder.resolve("returns"));
        return folder.resolve("returns/dddlens.yaml");
    }

    @BeforeEach
    void open() throws IOException {
        Files.createDirectories(folder.resolve("sources/returns"));
        Files.writeString(config(), "version: 1\nbasePackage: com.example\nscope: { packages: [domain..] }\n",
            StandardCharsets.UTF_8);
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
        service = new ProcessMessageService(snapshots, new YamlConfigurationEditAdapter());
    }

    @Test
    @DisplayName("writes an assignment, replaces it for the same message and names all assignments")
    void shouldAssignMessages() throws IOException {
        service.assign(new ProcessMessageCommand("returns", "return.received", "returns", null));
        service.assign(new ProcessMessageCommand("returns", "return.closed", null, "returns.yaml#closed"));
        final ProcessMessageResult result = service.assign(new ProcessMessageCommand("returns", "return.received",
            "returns.in", null));

        assertThat(result.application()).isEqualTo("returns");
        assertThat(result.file()).endsWith("dddlens.yaml");
        assertThat(result.messages()).containsExactly("return.received → returns.in",
            "return.closed → returns.yaml#closed");
        assertThat(Files.readString(config(), StandardCharsets.UTF_8))
            .contains("processes:\n  messages:\n").doesNotContain("channel: returns }");
    }

    @Test
    @DisplayName("rejects an unknown application, a section it cannot change and an assignment without a target")
    void shouldRejectWrongInput() throws IOException {
        assertThatThrownBy(() -> service.assign(new ProcessMessageCommand("other", "m", "c", null)))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        Files.writeString(config(), "version: 1\nbasePackage: com.example\nscope: { packages: [domain..] }\n"
            + "processes: { messages: [] }\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.assign(new ProcessMessageCommand("returns", "m", "c", null)))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.INVALID_CONFIGURATION));
        assertThatThrownBy(() -> new ProcessMessageCommand("returns", "m", " ", null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessMessageCommand(" ", "m", "c", null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
