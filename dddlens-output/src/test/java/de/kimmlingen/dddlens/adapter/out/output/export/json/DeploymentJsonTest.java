package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceGroup;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deliveries and catalogue in the export of the system")
class DeploymentJsonTest {

    @TempDir
    private Path dir;

    private static SystemModel system() {
        final List<Resource> resources = List.of(
            new Resource("Deployment", "apps", "order", "shop", Map.of("app", "order"), List.of("Secret/db"),
                "templates/deployment.yaml", new ResourceConcept.Workload(ImageRef.parse("example/order:1"), 2,
                    Map.of("memory", "1Gi"), null, List.of(new ResourceConcept.Probe("liveness", "/q", "8080")),
                    List.of(new ResourceConcept.EnvironmentEntry("A", "1", null, null)), null, Map.of("app",
                        "order"), false), "order").at(4),
            new Resource("VirtualService", "networking.istio.io", "pay", "shop", null, null, null,
                new ResourceConcept.ConnectionRule("payment", new ResourceConcept.Retries(3, null),
                    Duration.ofSeconds(5), null, null), "order"),
            new Resource("PodDisruptionBudget", "policy", "order", "shop", null, null, null,
                new ResourceConcept.Described(List.of("x"), null, ResourceGroup.OTHER), "order"));
        final DeploymentModel model = new DeploymentModel(List.of(new DeliveryDefinition("order-test",
            DeliveryDefinition.Kind.SINGLE, List.of(new DeliveryDefinition.Source("r", "main", "charts/order",
                List.of(new DeliveryDefinition.ValuesReference("r", "main", "values.yaml")), false, null)), "shop",
            null, null, new DeliveryDefinition.Origin("r", "main", "apps/a.yaml", 3), null)),
            List.of(new Environment("test", List.of("test"), "shop", null)), List.of(new Delivery("order-test",
                new Delivery.ChartSource("r", null, "main", "abc", "charts/order", "order", "1.0.0", ""), null,
                "shop", "test", null, List.of("order"), Delivery.Rendering.RENDERED, null, resources)),
            Map.of("Deployment", new ResourceIcon("Deployment", ResourceIcon.Origin.OFFICIAL, "<svg/>", "<svg/>",
                null)), null, null, null);
        final Catalog catalog = new Catalog(List.of(new CatalogEntry(CatalogEntry.Kind.COMPONENT, "order", null,
            null, "team", null, null, null, null, null, null, null, null, null, "catalog-info.yaml")),
            Map.of("order", "order"));
        return new SystemModel(null, null, null, null, null, null, null, null).withDeployment(model, catalog,
            List.of());
    }

    @Test
    @DisplayName("writes deliveries, trees and catalogue and reads them back unchanged")
    void shouldRoundTrip() throws Exception {
        final SystemModel system = system();
        final Path file = new SystemExportAdapter().write(system, new SystemSettings(dir, false, "en", false));
        final JsonNode root = new ObjectMapper().readTree(Files.readString(file));

        assertThat(root.path("deployment").path("deliveries").get(0).path("resources").get(0).path("concept")
            .path("type").asText()).isEqualTo("workload");
        assertThat(root.path("deployment").path("deliveries").get(0).path("resources").get(1).path("concept")
            .path("timeout").asText()).isEqualTo("5s");
        assertThat(root.path("deployment").path("trees").get(0).path("frames").get(0).path("rows")).hasSize(3);
        assertThat(DeploymentJson.deployment(root.path("deployment"))).isEqualTo(system.deployment());
        assertThat(DeploymentJson.trees(root.path("deployment"))).hasSize(1);
        assertThat(DeploymentJson.catalog(root.path("catalog"))).isEqualTo(system.catalog());
        assertThat(DeploymentJson.deployment(root.path("missing"))).isSameAs(DeploymentModel.NONE);
        final de.kimmlingen.dddlens.domain.export.ExportedDeployment read = new SystemExportReaderAdapter().read(
            Files.readString(file), "now").deployment();
        assertThat(read.model()).isEqualTo(system.deployment());
        assertThat(read.tree("test", "order")).isPresent();
    }

    @Test
    @DisplayName("nennt je Auslieferung die Prozesse und zeigt sie im Baum als Karten mit Ziel PROCESS")
    void shouldNameTheProcessesOfEachDelivery() throws Exception {
        final SystemModel system = system().withProcessLinks(List.of(new ProcessLink("order", "ordering", "Ordering",
            true, null, null, null, null), new ProcessLink("billing", "invoice", null, true, null, null, null, null)));

        final Path file = new SystemExportAdapter().write(system, new SystemSettings(dir, false, "en", false));
        final JsonNode deployment = new ObjectMapper().readTree(Files.readString(file)).path("deployment");

        assertThat(deployment.path("deliveries").get(0).path("processes").toString()).isEqualTo("[\"ordering\"]");
        final JsonNode card = deployment.path("trees").get(0).path("sources").get(2);
        assertThat(card.path("kind").asText()).isEqualTo("Process");
        assertThat(card.path("target").path("kind").asText()).isEqualTo("PROCESS");
        assertThat(card.path("target").path("key").asText()).isEqualTo("ordering");
        // reading back ignores the names of the processes, which the process map holds
        assertThat(DeploymentJson.deployment(deployment)).isEqualTo(system.deployment());
    }

    @Test
    @DisplayName("writes nothing new without deliveries")
    void shouldLeaveExportAlone() throws Exception {
        final Path file = new SystemExportAdapter().write(new SystemModel(null, null, null, null, null, null, null,
            null), new SystemSettings(dir, false, "en", false));

        assertThat(Files.readString(file)).doesNotContain("deployment", "catalog");
    }
}
