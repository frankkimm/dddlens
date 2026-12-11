package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documents the example applications through their workspace file, from outside their builds. The artifacts are
 * resolved to the class folders of this build.
 */
@DisplayName("Workspace file of the examples")
class ExamplesWorkspaceAcceptanceTest {

    private static final Path ROOT = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize().getParent();

    private static final List<String> EXAMPLES = List.of("order-markers", "order-yaml", "order-mixed",
        "order-conflicts", "order-application-only", "order-adapters");

    @Test
    @DisplayName("documents all examples through their workspace file like the single runs")
    void shouldDocumentExamplesThroughWorkspace() throws IOException {
        final Path workspace = ROOT.resolve("dddlens-examples/workspace/dddlens-workspace.yaml");
        final ExampleArtifactResolution examples = new ExampleArtifactResolution(
            artifactId -> Examples.classes(artifactId.replaceFirst("^example-", "")));

        final WorkspaceResult result = new DddlensRunner(examples).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.successful()).isTrue();
        assertThat(result.applications()).extracting(ApplicationResult::name).containsExactlyElementsOf(EXAMPLES);
        for (final String example : EXAMPLES) {
            Examples.run(example, "workspace-single-" + example, false);
            GoldenFiles.assertSameContentApartFromApplicationVersion(Examples.output("workspace-single-" + example),
                workspace.getParent().resolve("target").resolve(example), WorkspaceAcceptanceTest.OUTPUTS);
        }
    }
}
