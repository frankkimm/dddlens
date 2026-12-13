package de.kimmlingen.dddlens.adapter.out.yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentResult;
import de.kimmlingen.dddlens.application.recording.usecase.AssignDeploymentHandler;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Auslieferungen aus der Web-UI einer Anwendung zuordnen")
class AssignDeploymentHandlerTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: shop
            directory: sources/shop
            deployment:
              images: [example/shop]
        """;

    @TempDir
    private Path folder;

    private Path file;
    private WorkspaceSnapshotService snapshots;
    private AssignDeploymentHandler handler;

    @BeforeEach
    void open() throws IOException {
        Files.createDirectories(folder.resolve("sources/shop"));
        file = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(file, WORKSPACE, StandardCharsets.UTF_8);
        final TextFilePort files = new TextFilePort() {
            @Override
            public Optional<String> read(final Path path) {
                return Optional.empty();
            }

            @Override
            public Optional<Instant> modified(final Path path) {
                return Optional.empty();
            }

            @Override
            public List<Path> write(final Path directory, final List<Document> documents) {
                return List.of();
            }
        };
        snapshots = new WorkspaceSnapshotService(new YamlWorkspaceAdapter(), files, (json, label) -> null,
            (json, label) -> null, new RunRecordPort() {
                @Override
                public List<RunRecord> read(final Path directory) {
                    return List.of();
                }

                @Override
                public void write(final Path directory, final List<RunRecord> records) {
                    // nothing recorded here
                }
            });
        handler = new AssignDeploymentHandler(snapshots, new YamlWorkspaceEditAdapter());
    }

    @Test
    @DisplayName("ergänzt Images und Charts der Anwendung und lässt genannte stehen")
    void shouldAddImagesAndCharts() throws IOException {
        snapshots.open(file);

        final DeploymentAssignmentResult result = handler.execute(new DeploymentAssignmentCommand("shop",
            List.of(" example/shop ", "example/shop-worker", ""), List.of("charts/shop")));

        assertThat(result.application()).isEqualTo("shop");
        assertThat(result.images()).containsExactly("example/shop", "example/shop-worker");
        assertThat(result.charts()).containsExactly("charts/shop");
        assertThat(Files.readString(file)).contains("example/shop-worker", "charts/shop");
    }

    @Test
    @DisplayName("lehnt unbekannte Anwendungen, Aufträge ohne Image und Chart und einen ungeöffneten Workspace ab")
    void shouldRejectWhatItCannotAssign() {
        final DeploymentAssignmentCommand command = new DeploymentAssignmentCommand("shop", null, List.of("c"));
        assertThatThrownBy(() -> handler.execute(command)).isInstanceOfSatisfying(DddlensException.class,
            e -> assertThat(e.code()).isEqualTo(DddlensException.INVALID_WORKSPACE));
        snapshots.open(file);

        assertThatThrownBy(() -> handler.execute(new DeploymentAssignmentCommand("billing", List.of("x"), null)))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> new DeploymentAssignmentCommand("shop", List.of(" "), List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeploymentAssignmentCommand(" ", List.of("x"), null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
