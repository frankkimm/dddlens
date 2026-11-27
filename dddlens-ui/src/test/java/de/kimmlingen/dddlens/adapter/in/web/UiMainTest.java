package de.kimmlingen.dddlens.adapter.in.web;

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
