package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentNaming;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Deliveries in the workspace file")
class YamlDeploymentSettingsTest {

    private final YamlWorkspaceAdapter adapter = new YamlWorkspaceAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads sources, mappings, naming, time limit, catalogue files and hints of the applications")
    void shouldReadDeployments() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
                deployment:
                  images: [example/order]
                  charts: [charts/order]
              - name: shipping
                analysis: com.example:shipping:1.0
            deployments:
              sources:
                - repository: https://git.example.com/shop-deploy.git
                  paths: [apps/]
                - repository: ../order
                  ref: v1.4.0
                  charts:
                    - path: charts/order
                      environments:
                        - name: test
                          values: [charts/order/values-test.yaml]
              repositories:
                - from: https://git.internal.example/
                  to: ../mirror/
              environments:
                pattern: "shop-(?<stage>.+)"
                from: application
              timeout: 90s
              helm: tools/helm
              buildDependencies: false
            catalogs:
              - ../catalog/all.yaml
            """));

        final DeploymentSettings deployment = workspace.deployment();
        assertThat(deployment.enabled()).isTrue();
        assertThat(deployment.sources()).hasSize(2);
        assertThat(deployment.sources().getFirst().repository()).isEqualTo("https://git.example.com/shop-deploy.git");
        assertThat(deployment.sources().getFirst().ref()).isEqualTo("main");
        assertThat(deployment.sources().getFirst().paths()).containsExactly("apps/");
        // a relative path keeps its spelling for the outputs and is reached as the folder
        assertThat(deployment.sources().get(1).repository()).isEqualTo("../order");
        assertThat(deployment.reach("../order")).isEqualTo(slashed(dir.resolve("../order")));
        assertThat(deployment.sources().get(1).charts().getFirst().environments().getFirst().namespace())
            .isEqualTo("test");
        assertThat(deployment.reach("https://git.internal.example/shop/a.git")).isEqualTo(
            slashed(dir.resolve("../mirror")) + "/shop/a.git");
        assertThat(deployment.environments().from()).isEqualTo(EnvironmentNaming.Basis.DEFINITION);
        assertThat(deployment.environments().pattern().pattern()).isEqualTo("shop-(?<stage>.+)");
        assertThat(deployment.timeout()).isEqualTo(Duration.ofSeconds(90));
        assertThat(deployment.tool()).isEqualTo(dir.resolve("tools/helm"));
        assertThat(deployment.buildDependencies()).isFalse();
        assertThat(deployment.catalogs()).containsExactly("../catalog/all.yaml");
        assertThat(deployment.hints("order")).hasValueSatisfying(hints -> {
            assertThat(hints.images()).containsExactly("example/order");
            assertThat(hints.charts()).containsExactly("charts/order");
        });
        assertThat(deployment.hints("shipping")).isEmpty();
    }

    @Test
    @DisplayName("names no deliveries without the keys")
    void shouldStayEmptyWithoutKeys() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
            """));

        assertThat(workspace.deployment().any()).isFalse();
        assertThat(workspace.select(java.util.Set.of("order")).deployment()).isSameAs(workspace.deployment());
    }

    @Test
    @DisplayName("refuses unknown keys, missing sources, wrong durations and patterns with the place")
    void shouldRefuseMistakes() throws IOException {
        final String head = """
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
            deployments:
            """;

        final Path unknown = write(head + "  sources: [{ repository: a, branch: main }]\n");
        assertThatThrownBy(() -> adapter.load(unknown)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("branch");
        final Path missing = write(head + "  timeout: 60s\n");
        assertThatThrownBy(() -> adapter.load(missing)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("sources");
        final Path duration = write(head + "  sources: [{ repository: a }]\n  timeout: soon\n");
        assertThatThrownBy(() -> adapter.load(duration)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("at line 7").hasMessageContaining("(deployments.timeout)");
        final Path pattern = write(head + "  sources: [{ repository: a }]\n  environments: { pattern: \"(\" }\n");
        assertThatThrownBy(() -> adapter.load(pattern)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("(deployments.environments)");
        final Path from = write(head + "  sources: [{ repository: a }]\n  environments: { from: cluster }\n");
        assertThatThrownBy(() -> adapter.load(from)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("known: namespace, application");
    }

    private static String slashed(final Path path) {
        return path.normalize().toString().replace('\\', '/');
    }

    private Path write(final String content) throws IOException {
        return Files.writeString(dir.resolve("dddlens-workspace.yaml"), content, StandardCharsets.UTF_8);
    }
}
