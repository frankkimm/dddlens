package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("The module for deliveries in the Maven plugin")
class OnDemandDeploymentTest {

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: order
            analysis: com.example:order:1.0
        """;

    @TempDir
    private Path dir;

    private final List<List<ArtifactCoordinate>> asked = new ArrayList<>();

    private final ArtifactResolutionPort resolution = (analysis, classpath, repository) -> {
        asked.add(analysis);
        return new AnalysisInput(List.of(), List.of(), null, null, null);
    };

    @Test
    @DisplayName("is no dependency of the plugin")
    void shouldNotBeOnClassPath() {
        assertThat(getClass().getClassLoader().getResource("META-INF/dddlens/module/dddlens-deployment.properties"))
            .isNull();
        assertThat(getClass().getClassLoader().getResource("com/marcnuri/helm/Helm.class")).isNull();
    }

    @Test
    @DisplayName("is not resolved for a workspace without deliveries")
    void shouldResolveNothingWithoutDeployments() throws Exception {
        new DddlensRunner(resolution, mojo(WORKSPACE).plugins());

        assertThat(asked).isEmpty();
    }

    @Test
    @DisplayName("is resolved from the repositories of the build for a workspace with deliveries")
    void shouldResolveWithDeployments() throws Exception {
        new DddlensRunner(resolution, mojo(WORKSPACE + """
            deployments:
              sources:
                - repository: https://example.org/shop.git
            """).plugins());

        assertThat(asked).singleElement().satisfies(coordinates -> assertThat(coordinates)
            .extracting(coordinate -> coordinate.groupId() + ":" + coordinate.artifactId())
            .containsExactly("de.kimmlingen.dddlens:dddlens-deployment"));
    }

    private WorkspaceMojo mojo(final String workspace) throws IOException, ReflectiveOperationException {
        final Path file = Files.writeString(dir.resolve("dddlens-workspace.yaml"), workspace);
        final WorkspaceMojo mojo = new WorkspaceMojo();
        final Field field = WorkspaceMojo.class.getDeclaredField("workspaceFile");
        field.setAccessible(true);
        field.set(mojo, file);
        return mojo;
    }
}
