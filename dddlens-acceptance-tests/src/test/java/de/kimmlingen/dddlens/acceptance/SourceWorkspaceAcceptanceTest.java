package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A project that was never built is analysed and documented from its sources: a copy of an example without
 * {@code target}, named in a workspace file by its project directory only.
 */
@DisplayName("Analysis and documentation from sources")
class SourceWorkspaceAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    private static final Path WORK = Path.of("target/acceptance/sources").toAbsolutePath();

    private Path project;

    @BeforeEach
    void copyExample() throws IOException {
        delete(WORK);
        project = WORK.resolve("projects/order-adapters");
        copy(EXAMPLES.resolve("order-adapters/src"), project.resolve("src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), project.resolve("pom.xml"));
    }

    @Test
    @DisplayName("documents a project without build from its sources and leaves the project unchanged")
    void shouldDocumentFromSources() throws IOException {
        final Path workspace = workspace("""
            version: 1
            applications:
              - name: order-adapters
                directory: ../projects/order-adapters
                config: %s
            """.formatted(EXAMPLES.resolve("order-adapters/dddlens.yaml").toAbsolutePath().toString()
                .replace('\\', '/')));
        final SortedMap<String, String> before = checksums(project);

        final WorkspaceResult result = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));

        final ApplicationResult application = result.applications().getFirst();
        assertThat(application.failure()).as("failure").isNull();
        assertThat(application.outputDirectory().resolve("model.json")).exists();
        assertThat(Files.readString(application.outputDirectory().resolve("model.json"), StandardCharsets.UTF_8))
            .contains("OrderEntity", "fk_order_line_order");
        assertThat(checksums(project)).isEqualTo(before);
        assertThat(project.resolve("target")).doesNotExist();
        assertThat(application.outputDirectory().resolve("build.log")).doesNotExist();
    }

    @Test
    @DisplayName("names the basis, a type generated during the build and files in other languages in report and export")
    void shouldReportWhatSourcesDoNotShow() throws IOException {
        Files.writeString(project.resolve("src/main/java/com/example/shop/adapter/in/rest/StatusController.java"), """
            package com.example.shop.adapter.in.rest;

            import com.example.shop.api.StatusApi;

            public class StatusController implements StatusApi {
                public String status() {
                    return "up";
                }
            }
            """, StandardCharsets.UTF_8);
        Files.writeString(project.resolve("src/main/java/com/example/shop/Script.kt"), "class Script",
            StandardCharsets.UTF_8);
        final Path workspace = workspace("""
            version: 1
            applications:
              - name: order-adapters
                directory: ../projects/order-adapters
                config: %s
            """.formatted(EXAMPLES.resolve("order-adapters/dddlens.yaml").toAbsolutePath().toString()
                .replace('\\', '/')));

        final ApplicationResult application = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null)).applications().getFirst();

        final String report = Files.readString(application.report(), StandardCharsets.UTF_8);
        assertThat(report).contains("## Basis", "sources compiled by dddlens", "Not available from sources",
            "`StatusApi` | `com.example.shop.adapter.in.rest.StatusController`",
            "com.example.shop.adapter.in.rest.StatusController#status", "src/main/java/com/example/shop/Script.kt");
        final String export = Files.readString(application.outputDirectory().resolve("model.json"),
            StandardCharsets.UTF_8);
        assertThat(export).contains("\"basis\": {", "\"kind\": \"sources\"", "\"StatusApi\": [",
            "\"reason\": \"other-language\"");
    }

    @Test
    @DisplayName("lists a controller as open in the system report when its annotation is missing in the sources")
    void shouldListUnresolvedInterfacesAsOpen() throws IOException {
        Files.writeString(project.resolve("src/main/java/com/example/shop/adapter/in/rest/HealthController.java"), """
            package com.example.shop.adapter.in.rest;

            import org.springframework.web.bind.annotation.GetMapping;
            import org.springframework.web.bind.annotation.RestController;

            @RestController
            public class HealthController {
                @GetMapping("/health")
                public String health() {
                    return "up";
                }
            }
            """, StandardCharsets.UTF_8);
        final Path workspace = workspace("""
            version: 1
            applications:
              - name: order-adapters
                directory: ../projects/order-adapters
                config: %s
            """.formatted(EXAMPLES.resolve("order-adapters/dddlens.yaml").toAbsolutePath().toString()
                .replace('\\', '/')));

        final WorkspaceResult result = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));

        assertThat(result.applications().getFirst().failure()).as("failure").isNull();
        final String report = Files.readString(result.system().report(), StandardCharsets.UTF_8);
        assertThat(report).contains("<h2>Open</h2>", "com.example.shop.adapter.in.rest.HealthController",
            "is missing in the sources");
    }

    @Test
    @DisplayName("names an inbound adapter that implements a missing interface, but not other classes that do")
    void shouldNameInboundAdapterWithMissingInterface() throws IOException {
        Files.writeString(project.resolve("src/main/java/com/example/shop/adapter/in/rest/StockResource.java"), """
            package com.example.shop.adapter.in.rest;

            import com.example.shop.generated.StockApi;

            // the generated interface holds the annotations of the endpoints
            public class StockResource implements StockApi {
                public String stock() {
                    return "many";
                }
            }
            """, StandardCharsets.UTF_8);
        Files.writeString(project.resolve("src/main/java/com/example/shop/application/StockMapper.java"), """
            package com.example.shop.application;

            public class StockMapper implements com.example.shop.generated.MapperBase {
            }
            """, StandardCharsets.UTF_8);
        final Path workspace = workspace("""
            version: 1
            applications:
              - name: order-adapters
                directory: ../projects/order-adapters
                config: %s
            """.formatted(EXAMPLES.resolve("order-adapters/dddlens.yaml").toAbsolutePath().toString()
                .replace('\\', '/')));

        final WorkspaceResult result = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));

        assertThat(result.applications().getFirst().failure()).as("failure").isNull();
        final String report = Files.readString(result.system().report(), StandardCharsets.UTF_8);
        assertThat(report).contains("StockResource implements the missing type StockApi; its interface cannot be "
            + "recognised - add the artifact of StockApi to the class path").doesNotContain("StockMapper implements");
    }

    @Test
    @DisplayName("proposes a configuration for a project without build and without configuration")
    void shouldAnalyseFromSources() throws IOException {
        final Path workspace = workspace("""
            version: 1
            applications:
              - name: order-adapters
                directory: ../projects/order-adapters
                source: sources
            """);
        final SortedMap<String, String> before = checksums(project);

        final WorkspaceAnalysisResult result = new DddlensRunner().analyzeWorkspace()
            .execute(new AnalyzeWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null, null));

        final WorkspaceAnalysisResult.ApplicationAnalysis analysis = result.applications().getFirst();
        assertThat(analysis.failure()).as("failure").isNull();
        assertThat(analysis.result().configurationWritten()).isNotNull();
        assertThat(workspace.resolveSibling("order-adapters/dddlens.yaml")).exists();
        assertThat(analysis.result().report()).exists();
        assertThat(checksums(project)).isEqualTo(before);
    }

    private static Path workspace(final String text) throws IOException {
        final Path file = WORK.resolve("workspace/dddlens-workspace.yaml");
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static SortedMap<String, String> checksums(final Path root) throws IOException {
        final SortedMap<String, String> sums = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                sums.put(root.relativize(file).toString().replace('\\', '/'), sha256(Files.readAllBytes(file)));
            }
        }
        return sums;
    }

    private static String sha256(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                final Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    private static void delete(final Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (final Path file : files.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) {
                Files.delete(file);
            }
        }
    }
}
