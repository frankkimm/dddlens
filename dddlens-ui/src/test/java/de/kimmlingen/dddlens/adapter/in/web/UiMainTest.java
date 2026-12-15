package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Start of the web UI")
class UiMainTest {

    /** Example application read from its sources, so that a run needs no build. */
    private static final Path ORDER = Path.of("..", "dddlens-examples", "order-spring").toAbsolutePath().normalize();

    private final ByteArrayOutputStream text = new ByteArrayOutputStream();
    private final PrintStream out = new PrintStream(text, true, StandardCharsets.UTF_8);

    @TempDir
    private Path folder;

    @Test
    @DisplayName("runs a workspace, then serves its views from the outputs of that run")
    void shouldRunAndServeAWorkspace() throws Exception {
        final Path workspace = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            system:
              output: target/system
            applications:
              - name: order
                version: 1.0.0
                directory: %s
                source: sources
                config: %s
                output: target/order
            """.formatted(yaml(ORDER), yaml(ORDER.resolve("dddlens.yaml"))), StandardCharsets.UTF_8);

        final UiMain.Started ran = UiMain.start(new UiMain.Options(workspace, "127.0.0.1", 0, false, Set.of(), true),
            out);

        assertThat(ran).isEqualTo(new UiMain.Started(null, 0));
        assertThat(folder.resolve("target/order/model.json")).exists();
        assertThat(folder.resolve("dddlens-run.json")).exists();

        final UiMain.Started started = UiMain.start(new UiMain.Options(workspace, "127.0.0.1", 0, false, null,
            false), out);
        try {
            assertThat(started.server()).isNotNull();
            final String address = text.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith("dddlens ui ")).findFirst().orElseThrow();
            final String base = address.substring(address.indexOf("http://"));
            final HttpResponse<String> system = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(base + "api/query/system")).build(),
                HttpResponse.BodyHandlers.ofString());
            assertThat(system.statusCode()).isEqualTo(200);
            assertThat(system.body()).contains("\"order\"");
            assertThat(text.toString(StandardCharsets.UTF_8)).contains("Workspace: " + workspace);
        } finally {
            started.server().close();
        }
    }

    @Test
    @DisplayName("reports a failed system overview as the command line, ends a run only with 1, marks it outdated")
    void shouldReportAFailedOverview() throws Exception {
        final Path workspace = folder.resolve("dddlens-workspace.yaml");
        final String applications = """
            version: 1
            system:
              output: target/system
            applications:
              - name: order
                version: 1.0.0
                directory: %s
                source: sources
                config: %s
                output: target/order
            externalSystems:
              - name: bank
                kind: partner
            """.formatted(yaml(ORDER), yaml(ORDER.resolve("dddlens.yaml")));
        Files.writeString(workspace, applications, StandardCharsets.UTF_8);
        assertThat(UiMain.start(new UiMain.Options(workspace, "127.0.0.1", 0, false, Set.of(), true), out))
            .isEqualTo(new UiMain.Started(null, 0));
        assertThat(text.toString(StandardCharsets.UTF_8)).contains("[system] overview ");
        // a declared relation with a client the code does not have stops the overview
        Files.writeString(workspace, applications + """
            relations:
              - from: order
                client: MissingClient
                to: bank
            """, StandardCharsets.UTF_8);

        final UiMain.Started failed = UiMain.start(new UiMain.Options(workspace, "127.0.0.1", 0, false, Set.of(),
            true), out);

        assertThat(failed).isEqualTo(new UiMain.Started(null, UiMain.RUN_FAILED));
        assertThat(text.toString(StandardCharsets.UTF_8)).containsPattern(
            "\\[system] overview failed - DDDLENS-\\d+ [^\\n]*MissingClient");
        assertThat(text.toString(StandardCharsets.UTF_8).lines().filter(line -> line.contains("[system] overview failed")))
            .as("a failed overview names no folder").singleElement().asString().doesNotContain(" -> ");
        assertThat(Files.readString(folder.resolve("dddlens-run.json"), StandardCharsets.UTF_8))
            .contains("\"system\": {", "\"status\": \"FAILED\"", "MissingClient");
        final UiMain.Started started = UiMain.start(new UiMain.Options(workspace, "127.0.0.1", 0, false, null,
            false), out);
        try {
            final String address = text.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith("dddlens ui ")).findFirst().orElseThrow();
            final HttpResponse<String> system = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(
                address.substring(address.indexOf("http://")) + "api/query/system")).build(),
                HttpResponse.BodyHandlers.ofString());
            // the overview of the first run stays, marked as outdated with the cause
            assertThat(system.body()).containsPattern("\"outdated\":\"DDDLENS-\\d+ [^\"]*MissingClient");
        } finally {
            started.server().close();
        }
    }

    @Test
    @DisplayName("takes a run with error findings in a written overview as failed, like the command line")
    void shouldFailOnErrorFindings() {
        final Path system = Path.of("out/system");
        final SystemResult findings = new SystemResult(system, system.resolve("index.html"), 3, 2, null, false);
        final SystemResult warnings = new SystemResult(system, system.resolve("index.html"), 3, 0, null, false);
        assertThat(UiMain.failed(new WorkspaceResult(folder, List.of(), null, findings))).isTrue();
        assertThat(UiMain.failed(new WorkspaceResult(folder, List.of(), null, warnings))).isFalse();
        assertThat(UiMain.failed(new WorkspaceResult(folder, List.of(), null,
            SystemResult.failed(system, "DDDLENS-007 x")))).isTrue();
    }

    @Test
    @DisplayName("ends with exit code 2 for a missing workspace file and a port in use")
    void shouldRejectAWrongStart() throws Exception {
        final UiMain.Started missing = UiMain.start(new UiMain.Options(folder.resolve("missing.yaml"), "127.0.0.1", 0,
            false, null, false), out);
        assertThat(missing).isEqualTo(new UiMain.Started(null, UiMain.INVALID_INPUT));

        try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            final UiMain.Started busy = UiMain.start(new UiMain.Options(null, "127.0.0.1", taken.getLocalPort(),
                false, null, false), out);
            assertThat(busy).isEqualTo(new UiMain.Started(null, UiMain.INVALID_INPUT));
        }
        assertThat(text.toString(StandardCharsets.UTF_8)).contains("is in use; choose another one with --port");
    }

    private static String yaml(final Path path) {
        return "'" + path.toString().replace('\\', '/') + "'";
    }
}
