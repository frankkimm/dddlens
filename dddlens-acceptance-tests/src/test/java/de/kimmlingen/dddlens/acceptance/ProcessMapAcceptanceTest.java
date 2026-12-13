package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Makes the process map of a workspace with three applications with processes: the ordering process starts the
 * payment process of another application by a call activity, a step of invoicing books at the ledger, a partner
 * system, over a REST client.
 */
@Tag("slow")
@DisplayName("Process map of the system")
class ProcessMapAcceptanceTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: ordering
            analysis: com.example.examples:process-collaboration:1.0
            config: %1$s/process-collaboration/dddlens.yaml
          - name: payments
            analysis: com.example.examples:process-messages:1.0
            config: %1$s/process-messages/dddlens.yaml
          - name: invoicing
            analysis: com.example.examples:process-client:1.0
            config: %1$s/process-client/dddlens.yaml
        externalSystems:
          - name: ledger
            kind: partner
            description: Ledger that keeps the bookings
        relations:
          - from: invoicing
            client: LedgerClient
            to: ledger
        """;

    @Test
    @DisplayName("draws the processes in columns per application with the call between them and matches the golden files")
    void shouldDrawTheProcessMap() throws IOException {
        final Path directory = Examples.output("process-map");
        if (Files.isDirectory(directory)) {
            try (Stream<Path> files = Files.walk(directory)) {
                files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
            }
        }
        Files.createDirectories(directory);
        final Path workspace = Files.writeString(directory.resolve("dddlens-workspace.yaml"), WORKSPACE.formatted(
            Examples.classes("process-client").getParent().getParent().getParent().toAbsolutePath().normalize()
                .toString().replace('\\', '/')), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.applications()).hasSize(3);
        final Path system = directory.resolve("system");
        assertThat(Files.readString(system.resolve("system.json"), StandardCharsets.UTF_8))
            .contains("\"processLinks\"", "\"process\": \"payment\"", "\"stepCalls\"", "\"participant\": \"ledger\"",
                "\"client\": \"com.example.invoicing.adapter.out.ledger.LedgerClient\"");
        assertThat(Files.readString(system.resolve("system-process-map.puml"), StandardCharsets.UTF_8))
            .contains("left to right direction", "package \"ordering\"", "package \"payments\"",
                "C_ordering__Ordering --> C_payments__Payment : starts");
        GoldenFiles.assertMatches(system, "process-map", Set.of(".nomnoml", ".puml", ".json"));
    }
}
