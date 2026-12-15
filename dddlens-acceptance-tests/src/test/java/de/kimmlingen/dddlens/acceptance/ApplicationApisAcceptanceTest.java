package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Descriptions of interfaces listed for an application: an OpenAPI description becomes a contract of the system with
 * the application as provider.
 */
@DisplayName("Descriptions of interfaces of applications")
class ApplicationApisAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    @Test
    @DisplayName("makes an OpenAPI description under the interfaces of an application a contract it provides")
    void shouldMakeAnOpenApiDescriptionAContract() throws IOException {
        final Path folder = Examples.output("application-apis");
        Files.createDirectories(folder);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              output: target/system
            applications:
              - name: order-adapters
                version: 1.0.0
                directory: %1$s/order-adapters
                source: sources
                config: %1$s/order-adapters/dddlens.yaml
                output: target/order-adapters
                apis:
                  - %1$s/shop-web/api/orders-api.yaml
            """.formatted(EXAMPLES.toString().replace('\\', '/')), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.applications()).noneMatch(application -> application.failed());
        assertThat(result.system().failure()).isNull();
        final String system = Files.readString(folder.resolve("target/system/system.json"), StandardCharsets.UTF_8);
        assertThat(system).doesNotContain("DDDLENS-182").contains("\"apiContracts\"", "\"name\": \"Orders API\"",
            "\"application\": \"order-adapters\"", "DDDLENS-184", "listOrders");
        // the contracts are shown by the system page of the page model, the web UI and the export, not by the report
        assertThat(Files.readString(folder.resolve("target/system/index.html"), StandardCharsets.UTF_8))
            .doesNotContain("Interface specifications");
    }
}
