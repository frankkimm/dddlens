package de.kimmlingen.dddlens.adapter.out.yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.application.recording.model.ChannelAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.ChannelDeclarationResult;
import de.kimmlingen.dddlens.application.recording.model.ExternalChannelCommand;
import de.kimmlingen.dddlens.application.recording.service.ChannelDeclarationService;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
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

@DisplayName("Kanäle aus der Web-UI in die Workspace-Datei schreiben")
class ChannelDeclarationServiceTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: shop
            directory: sources/shop
        externalSystems:
          - name: billing-be
            kind: partner
        """;

    @TempDir
    private Path folder;

    private Path file;
    private ChannelDeclarationService service;

    @BeforeEach
    void open() throws IOException {
        Files.createDirectories(folder.resolve("sources/shop"));
        file = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(file, WORKSPACE, StandardCharsets.UTF_8);
        final TextFilePort files = new TextFilePort() {
            @Override
            public Optional<String> read(final Path path) {
                // the last run read one contract channel
                return path.endsWith("system.json") ? Optional.of("{}") : Optional.empty();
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
        final WorkspaceSnapshotService snapshots = new WorkspaceSnapshotService(new YamlWorkspaceAdapter(), files,
            (json, label) -> null, (json, label) -> new ExportedSystem(label, 1, null, null, null, null, null, null,
                List.of("Shop events#orderEvents")), new RunRecordPort() {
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
        service = new ChannelDeclarationService(snapshots, new YamlWorkspaceEditAdapter());
    }

    @Test
    @DisplayName("ordnet einen Kanal einem Vertragskanal zu und liest die Datei danach neu")
    void shouldAssignChannel() throws IOException {
        final ChannelDeclarationResult result = service.assign(new ChannelAssignmentCommand("shop", " orders.out ",
            "orderEvents"));

        assertThat(result.channels()).containsExactly("orders.out → orderEvents");
        assertThat(Files.readString(file, StandardCharsets.UTF_8))
            .contains("channels: [{ key: orders.out, contract: orderEvents }]");
    }

    @Test
    @DisplayName("trägt Empfang und Versand eines externen Systems ein")
    void shouldDeclareChannelsOfExternalSystems() {
        service.declareExternal(new ExternalChannelCommand("billing-be", false, "Shop events#orderEvents",
            "billing"));
        final ChannelDeclarationResult result = service.declareExternal(new ExternalChannelCommand("billing-be",
            true, "orderEvents", " "));

        assertThat(result.channels()).containsExactly("sends orderEvents",
            "receives Shop events#orderEvents (billing)");
    }

    @Test
    @DisplayName("lehnt unbekannte Anwendungen, externe Systeme und Vertragskanäle ab")
    void shouldRejectUnknownReferences() {
        assertThatThrownBy(() -> service.assign(new ChannelAssignmentCommand("other", "k", "orderEvents")))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> service.assign(new ChannelAssignmentCommand("shop", "k", "audit")))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> service.declareExternal(new ExternalChannelCommand("other", false, "orderEvents",
            null))).isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
    }
}
