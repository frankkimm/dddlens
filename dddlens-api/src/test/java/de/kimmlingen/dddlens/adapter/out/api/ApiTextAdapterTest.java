package de.kimmlingen.dddlens.adapter.out.api;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ApiTextAdapter")
class ApiTextAdapterTest {

    private static final String SPEC = "openapi: 3.0.3\n";

    @TempDir
    private Path root;

    private final ApiTextAdapter adapter = new ApiTextAdapter();

    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/openapi.yaml", exchange -> {
            final byte[] body = SPEC.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/missing", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    @DisplayName("reads a file, but neither a missing file nor a folder")
    void shouldReadAFile() throws IOException {
        final Path file = Files.writeString(root.resolve("orders.yaml"), SPEC, StandardCharsets.UTF_8);

        assertThat(adapter.file(file)).hasValue(SPEC);
        assertThat(adapter.file(root.resolve("missing.yaml"))).isEmpty();
        assertThat(adapter.file(root)).isEmpty();
    }

    @Test
    @DisplayName("reads the specification of a jar under any of its names")
    void shouldReadTheSpecificationOfAJar() throws IOException {
        final Path yaml = jar("api.jar", "META-INF/openapi.yaml", SPEC);
        final Path json = jar("api-json.jar", "META-INF/openapi.json", "{\"openapi\":\"3.1.0\"}");

        assertThat(adapter.archive(yaml)).hasValue(SPEC);
        assertThat(adapter.archive(json)).hasValue("{\"openapi\":\"3.1.0\"}");
    }

    @Test
    @DisplayName("finds nothing in a jar without a specification, in a broken or a missing jar")
    void shouldFindNothingInOtherArchives() throws IOException {
        final Path without = jar("other.jar", "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n");
        final Path broken = Files.writeString(root.resolve("broken.jar"), "no zip", StandardCharsets.UTF_8);

        assertThat(adapter.archive(without)).isEmpty();
        assertThat(adapter.archive(broken)).isEmpty();
        assertThat(adapter.archive(root.resolve("missing.jar"))).isEmpty();
    }

    @Test
    @DisplayName("reads an address over HTTP")
    void shouldReadAnAddress() {
        assertThat(adapter.address(base() + "/openapi.yaml")).hasValue(SPEC);
    }

    @Test
    @DisplayName("finds nothing at an address with an error status, that cannot be reached or is no HTTP address")
    void shouldFindNothingAtOtherAddresses() throws IOException {
        final int closed;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closed = socket.getLocalPort();
        }

        assertThat(adapter.address(base() + "/missing")).isEmpty();
        assertThat(adapter.address("http://127.0.0.1:" + closed + "/openapi.yaml")).isEmpty();
        assertThat(adapter.address("file:///openapi.yaml")).isEmpty();
        assertThat(adapter.address("no address")).isEmpty();
    }

    private String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private Path jar(final String name, final String entry, final String text) throws IOException {
        final Path jar = root.resolve(name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(text.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    @Test
    @DisplayName("finds AsyncAPI files of a project by their first key, outside of build output")
    void shouldFindAsyncApiFiles() throws IOException {
        final Path project = root.resolve("project");
        write(project.resolve("src/main/asyncapi/events.yaml"), "# events\n---\nasyncapi: 3.0.0\ninfo: {}\n");
        write(project.resolve("contracts/events.json"), "{\n  \"asyncapi\": \"2.6.0\"\n}");
        write(project.resolve("src/main/openapi/api.yaml"), SPEC);
        write(project.resolve("src/main/resources/application.yaml"), "app:\n  asyncapi: true\n");
        write(project.resolve("target/classes/events.yaml"), "asyncapi: 3.0.0\n");
        write(project.resolve("node_modules/x/asyncapi.yaml"), "asyncapi: 3.0.0\n");
        write(project.resolve("pom.xml"), "<project/>");
        write(project.resolve("out/production/events.yaml"), "asyncapi: 3.0.0\n");
        write(project.resolve("adapter/out/messaging/src/main/resources/events.yaml"), "asyncapi: 3.0.0\n");

        assertThat(adapter.asyncApiFiles(project)).extracting(file -> project.relativize(file).toString()
            .replace('\\', '/')).containsExactlyInAnyOrder("adapter/out/messaging/src/main/resources/events.yaml",
                "contracts/events.json", "src/main/asyncapi/events.yaml");
        assertThat(adapter.asyncApiFiles(root.resolve("missing"))).isEmpty();
    }

    private static void write(final Path file, final String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }
}
