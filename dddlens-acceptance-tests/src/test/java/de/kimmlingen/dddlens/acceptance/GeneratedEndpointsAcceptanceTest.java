package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Endpoints of a generated interface, read from the sources")
class GeneratedEndpointsAcceptanceTest {

    @Test
    @DisplayName("completes the endpoints of a controller whose generated interface is missing from the description")
    void shouldCompleteEndpointsFromTheDescription() throws IOException {
        final Path examples = Examples.classes("payment").getParent().getParent().getParent().toAbsolutePath()
            .normalize();
        final Path folder = Examples.output("generated-endpoints");
        final Path project = folder.resolve("projects/order-adapters");
        copy(examples.resolve("order-adapters"), project);
        Files.copy(examples.resolve("pom.xml"), folder.resolve("projects/pom.xml"), StandardCopyOption.REPLACE_EXISTING);
        // the interface is what the build would generate from the description; the controller names its own path
        Files.delete(project.resolve("src/main/java/com/example/shop/api/rest/OrdersApi.java"));
        final Path controller = project.resolve("src/main/java/com/example/shop/adapter/in/rest/OrdersController.java");
        Files.writeString(controller, Files.readString(controller, StandardCharsets.UTF_8).replace(
            "public class OrdersController", "@jakarta.ws.rs.Path(\"/orders\")\npublic class OrdersController"),
            StandardCharsets.UTF_8);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order-adapters
                directory: projects/order-adapters
                config: projects/order-adapters/dddlens.yaml
                source: sources
            frontends:
              - name: shop-web
                directory: %1$s/shop-web
                apis:
                  - %1$s/shop-web/api/orders-api.yaml
                prefixes:
                  - { prefix: /api/orders-service, application: order-adapters, rewrite: "" }
            """.formatted(examples.toString().replace('\\', '/')), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.applications()).as("the application is documented")
            .allSatisfy(application -> assertThat(application.failed()).isFalse());
        final AnalysedFrontend shop = result.frontends().getFirst();
        assertThat(shop.match().operations()).filteredOn(target -> target.operation().operationId().equals(
            "getOrder")).singleElement().satisfies(target -> {
                assertThat(target.endpoint()).isNotNull();
                assertThat(target.endpoint().adapter()).endsWith("OrdersController");
                assertThat(target.endpoint().method()).isEqualTo("getOrder");
                assertThat(target.endpoint().verb()).isEqualTo("GET");
                assertThat(target.endpoint().path()).isEqualTo("/orders/{id}");
            });
        assertThat(shop.match().operations()).extracting(ApiMatch.OperationTarget::endpoint)
            .filteredOn(endpoint -> endpoint != null).allSatisfy(endpoint ->
                assertThat(endpoint.verb()).isNotEqualTo("GENERATED"));
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.filter(Files::isRegularFile)
                .filter(file -> !from.relativize(file).toString().replace('\\', '/').startsWith("target/")).toList()) {
                final Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
