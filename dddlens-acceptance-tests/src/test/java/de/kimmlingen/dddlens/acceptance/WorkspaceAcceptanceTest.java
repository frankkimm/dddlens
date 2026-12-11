package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationOutcome;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Documents example applications through a workspace file and compares the outputs with the single-application
 * runs, which the Maven plugin uses.
 */
@DisplayName("Workspace of example applications")
class WorkspaceAcceptanceTest {

    static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".md", ".json");

    private static Path workspace;

    @BeforeAll
    static void writeWorkspace() throws IOException {
        final Path folder = Examples.output("workspace");
        Files.createDirectories(folder.resolve("order-default"));
        Files.copy(examples().resolve("order-yaml/dddlens.yaml"), folder.resolve("order-default/dddlens.yaml"),
            StandardCopyOption.REPLACE_EXISTING);
        workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order-yaml
                analysis: com.example.examples:order-yaml:1.0
                config: %1$s/order-yaml/dddlens.yaml
              - name: order-adapters
                version: 2.0
                analysis: com.example.examples:order-adapters
                classpath: [com.example.examples:shared:1.5, com.example.examples:order-adapters:2.0]
                config: %1$s/order-adapters/dddlens.yaml
                output: generated/order-adapters
              - name: order-default
                analysis: com.example.examples:order-yaml:1.0
            """.formatted(examples().toString().replace('\\', '/')), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("writes the same outputs as the single-application runs and an entry page")
    void shouldMatchSingleApplicationRuns() throws IOException {
        final ExampleArtifactResolution resolution = ExampleArtifactResolution.examples();

        final WorkspaceResult result = new DddlensRunner(resolution).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.successful()).isTrue();
        assertThat(result.applications()).extracting(ApplicationResult::name)
            .containsExactly("order-yaml", "order-adapters", "order-default");
        Examples.run("order-yaml", "single-order-yaml", false);
        Examples.run("order-adapters", "single-order-adapters", false);
        GoldenFiles.assertSameContentApartFromApplicationVersion(Examples.output("single-order-yaml"),
            folder().resolve("order-yaml"), OUTPUTS);
        GoldenFiles.assertSameContentApartFromApplicationVersion(Examples.output("single-order-adapters"),
            folder().resolve("generated/order-adapters"), OUTPUTS);
        GoldenFiles.assertSameContentApartFromApplicationVersion(Examples.output("single-order-yaml"),
            folder().resolve("order-default"), OUTPUTS);
        assertThat(result.index()).isEqualTo(folder().resolve("index.html"));
        assertThat(Files.readString(result.index(), StandardCharsets.UTF_8))
            .contains("href=\"order-yaml/index.html\"", "href=\"generated/order-adapters/report.html\"",
                "href=\"order-default/index.html\"");
    }

    @Test
    @DisplayName("fills in the version of the application and keeps an own version of an artifact")
    void shouldResolveVersions() {
        final ExampleArtifactResolution resolution = ExampleArtifactResolution.examples();

        new DddlensRunner(resolution).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, Set.of("order-adapters"), null, null));

        // the other applications may be resolved after it, so that its use cases continue into them
        assertThat(resolution.requests().getFirst()).extracting(ArtifactCoordinate::toString).containsExactly(
            "com.example.examples:order-adapters:2.0", "com.example.examples:shared:1.5");
    }

    @Test
    @DisplayName("documents only the selected application and lists the others on the entry page as not run")
    void shouldRunSelectedApplication() throws IOException {
        // Without the page of an earlier run; a run of selected applications would keep its rows of the others.
        Files.deleteIfExists(folder().resolve("index.html"));
        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, Set.of("order-yaml"), null, null));

        assertThat(result.applications()).extracting(ApplicationResult::name, ApplicationResult::outcome)
            .containsExactly(tuple("order-yaml", ApplicationOutcome.SUCCESSFUL));
        assertThat(Files.readString(result.index(), StandardCharsets.UTF_8))
            .contains("<td>order-yaml</td><td>successful</td>")
            .contains("<td>order-adapters</td><td>not run in this run</td>")
            .contains("<td>order-default</td><td>not run in this run</td>");
    }

    private static Path folder() {
        return workspace.getParent();
    }

    private static Path examples() {
        return Examples.classes("order-yaml").getParent().getParent().getParent().toAbsolutePath().normalize();
    }
}
