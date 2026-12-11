package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationOutcome;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Runs a workspace in which single applications fail and checks that the failures stay with their applications.
 */
@DisplayName("Workspace with failing applications")
class WorkspaceFailureAcceptanceTest {

    @Test
    @DisplayName("documents the other applications completely and reports the failed ones with their cause")
    void shouldIsolateFailures() throws IOException {
        final Path workspace = workspace("workspace-failure");

        final WorkspaceResult result = run(workspace);

        assertThat(result.successful()).isFalse();
        assertThat(result.applications()).extracting(ApplicationResult::name, ApplicationResult::outcome)
            .containsExactly(tuple("missing", ApplicationOutcome.FAILED), tuple("conflicts", ApplicationOutcome.FAILED),
                tuple("order-yaml", ApplicationOutcome.SUCCESSFUL));
        assertThat(result.applications().get(0).failure()).satisfies(failure -> {
            assertThat(failure.stage()).isEqualTo(FailureStage.RESOLUTION);
            assertThat(failure.message()).contains("com.example.examples:order-missing:1.0");
        });
        assertThat(result.applications().get(1).failure()).satisfies(failure -> {
            assertThat(failure.stage()).isEqualTo(FailureStage.FINDINGS);
            assertThat(failure.message()).endsWith("error finding(s); see report.md");
        });
        assertThat(result.applications().get(1).report()).exists();
        assertThat(folder(workspace).resolve("missing")).doesNotExist();
        Examples.run("order-yaml", "single-order-yaml-failure", false);
        GoldenFiles.assertSameContentApartFromApplicationVersion(Examples.output("single-order-yaml-failure"),
            folder(workspace).resolve("order-yaml"), WorkspaceAcceptanceTest.OUTPUTS);
        final Path page = Files.createDirectories(Examples.output("workspace-failure-index"));
        Files.copy(result.index(), page.resolve("index.html"), StandardCopyOption.REPLACE_EXISTING);
        GoldenFiles.assertMatches(page, "workspace-failure", Set.of(".html"));
    }

    @Test
    @DisplayName("writes the same outputs and entry page in two runs")
    void shouldBeDeterministic() throws IOException {
        final Path first = workspace("workspace-failure-first");
        final Path second = workspace("workspace-failure-second");

        run(first);
        run(second);

        GoldenFiles.assertSameContent(folder(first), folder(second), WorkspaceAcceptanceTest.OUTPUTS);
    }

    @Test
    @DisplayName("rejects an invalid workspace file before processing any application")
    void shouldRejectInvalidWorkspace() throws IOException {
        final String examples = examples();
        assertRejected("workspace-invalid-key", """
            version: 1
            applications:
              - name: order-yaml
                analysis: com.example.examples:order-yaml:1.0
                config: %s/order-yaml/dddlens.yaml
                outptu: elsewhere
            """.formatted(examples), "outptu");
        assertRejected("workspace-invalid-output", """
            version: 1
            applications:
              - name: order-yaml
                analysis: com.example.examples:order-yaml:1.0
                config: %1$s/order-yaml/dddlens.yaml
                output: shared
              - name: order-adapters
                analysis: com.example.examples:order-adapters:1.0
                config: %1$s/order-adapters/dddlens.yaml
                output: shared
            """.formatted(examples), "shared");
        assertRejected("workspace-invalid-project", """
            version: 1
            applications:
              - name: order-yaml
                analysis: com.example.examples:order-yaml:1.0
                config: %s/order-yaml/dddlens.yaml
                build:
                  directory: .
                  command: mvn -q install
            """.formatted(examples), "order-yaml");
    }

    private static void assertRejected(final String name, final String content, final String hint)
            throws IOException {
        final Path folder = clean(name);
        final Path file = Files.writeString(folder.resolve("dddlens-workspace.yaml"), content,
            StandardCharsets.UTF_8);

        assertThatThrownBy(() -> run(file)).as(name).isInstanceOf(DddlensException.class)
            .hasMessageContaining(DddlensException.INVALID_WORKSPACE).hasMessageContaining(hint);
        try (Stream<Path> files = Files.list(folder)) {
            assertThat(files).as(name).containsExactly(file);
        }
    }

    private static WorkspaceResult run(final Path workspace) {
        return new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));
    }

    private static Path workspace(final String name) throws IOException {
        final String content;
        try (InputStream in = WorkspaceFailureAcceptanceTest.class.getResourceAsStream("/workspace/with-failure.yaml")) {
            content = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("${examples}", examples());
        }
        return Files.writeString(clean(name).resolve("dddlens-workspace.yaml"), content, StandardCharsets.UTF_8);
    }

    private static Path clean(final String name) throws IOException {
        final Path folder = Examples.output(name);
        if (Files.exists(folder)) {
            try (Stream<Path> files = Files.walk(folder)) {
                files.sorted((a, b) -> b.compareTo(a)).forEach(file -> file.toFile().delete());
            }
        }
        return Files.createDirectories(folder);
    }

    private static Path folder(final Path workspace) {
        return workspace.getParent();
    }

    private static String examples() {
        return Examples.classes("order-yaml").getParent().getParent().getParent().toAbsolutePath().normalize()
            .toString().replace('\\', '/');
    }
}
