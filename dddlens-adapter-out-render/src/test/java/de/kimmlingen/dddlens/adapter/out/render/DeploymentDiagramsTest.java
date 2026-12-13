package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Diagrams of the trees of resources")
class DeploymentDiagramsTest {

    private static SystemModel system() {
        final Resource workload = new Resource("Deployment", "apps", "order", "shop-test", null, null,
            "templates/deployment.yaml", new ResourceConcept.Workload(ImageRef.parse("example/order:1.4"), 2, null,
                null, null, null, null, Map.of("app", "order"), false), "order").at(3);
        final Resource service = new Resource("Service", "", "order", "shop-test", null, null, null,
            new ResourceConcept.ServiceEndpoint(Map.of("app", "order"), null), "order");
        final Delivery delivery = new Delivery("order-test", new Delivery.ChartSource(
            "https://github.com/example/charts.git", null, "main", "abc123", "charts/order", "order", "1.2.0", ""),
            null, "shop-test", "test", null, List.of("order"), Delivery.Rendering.RENDERED, null,
            List.of(workload, service));
        final DeploymentModel model = new DeploymentModel(List.of(new DeliveryDefinition("order-test",
            DeliveryDefinition.Kind.SINGLE, null, "shop-test", null, null, new DeliveryDefinition.Origin("r", "main",
                "apps/order.yaml", 2), null)), List.of(new Environment("test", List.of("test"), "shop-test", null)),
            List.of(delivery), Map.of("Deployment", new ResourceIcon("Deployment", ResourceIcon.Origin.OFFICIAL,
                "<svg/>", "<svg/>", "sprite $res_deployment [48x48/16z] {\nabc\n}")), null, null, null);
        return new SystemModel(null, null, null, null, null, null, null, null).withDeployment(model, Catalog.NONE,
            List.of(SystemFinding.of(SystemFinding.Category.WORKLOAD_WITHOUT_PROBES, "order",
                "test order-test Deployment/order", "no probes")));
    }

    @Test
    @DisplayName("draws one diagram per application and environment with sprites, rows, findings and links")
    void shouldDrawTree() {
        final List<FrontendDiagrams.Texts> diagrams = new DeploymentDiagrams(system(), SystemTexts.of(
            new SystemSettings(Path.of("out").toAbsolutePath(), false, "de", false)), SourceCopies.NONE).diagrams();

        assertThat(diagrams).singleElement().satisfies(diagram -> {
            assertThat(diagram.name()).isEqualTo("deployment-test-order");
            assertThat(diagram.title()).isEqualTo("Betrieb – order – test");
            assertThat(diagram.plantUmlText()).contains("sprite $res_deployment [48x48/16z] {",
                "frame \"shop-test\"", "package \"Workload\"", "package \"Service und Zugang\"",
                "<$res_deployment{scale=0.5,color=#326ce5}> <size:9>DEPLOYMENT</size>\\n**order**",
                "⚠ workload-without-probes", "#line:c62828",
                "[[https://github.com/example/charts/blob/abc123/charts/order/templates/deployment.yaml#L3]]")
                .startsWith("@startuml").endsWith("@enduml");
            assertThat(diagram.nomnomlText()).contains("[<frame> shop-test|[<package> Workload|",
                "[<finding> Deployment: order;", "[<source> Application: order-test;apps/order.yaml:2]");
            assertThat(diagram.links()).containsEntry("Deployment: order",
                "https://github.com/example/charts/blob/abc123/charts/order/templates/deployment.yaml#L3");
        });
    }

    @Test
    @DisplayName("leaves a file of a repository without web view unlinked instead of naming its copy")
    void shouldNotLinkTheCopyWithoutWebView(@TempDir final Path copy) {
        final SystemModel own = system();
        final Delivery delivery = own.deployment().deliveries().getFirst();
        final Delivery hidden = new Delivery(delivery.definition(), new Delivery.ChartSource(
            "https://git.internal.example/charts.git", null, "main", "abc123", "charts/order", "order", "1.2.0", ""),
            null, delivery.namespace(), delivery.environment(), null, delivery.applications(), delivery.rendering(),
            null, delivery.resources());
        final SystemModel system = own.withDeployment(own.deployment().withDeliveries(List.of(hidden)),
            Catalog.NONE, List.of());
        final SourceCopies copies = new SourceCopies(Map.of(SourceCopies.key("https://git.internal.example/charts.git",
            "abc123"), copy));

        final FrontendDiagrams.Texts diagram = new DeploymentDiagrams(system, SystemTexts.of(new SystemSettings(
            copy, false, "en", false)), copies).diagrams().getFirst();

        assertThat(diagram.plantUmlText()).doesNotContain("[[file:")
            .doesNotContain(copy.toString().replace('\\', '/'));
        assertThat(diagram.links()).doesNotContainKey("Deployment: order");
    }

    @Test
    @DisplayName("writes the section Operations of the report with the matrix linked to the written trees")
    void shouldWriteOperationsInReport(@TempDir final Path dir) throws Exception {
        final SystemSettings settings = new SystemSettings(dir, false, "de", false);
        Files.writeString(dir.resolve("deployment-test-order.html"), "<html/>");

        final String report = Files.readString(new SystemReportAdapter().write(system(), settings));

        assertThat(report).contains("<h2 id=\"deployment\">Betrieb</h2>", "<th>test</th>",
            "<a href=\"deployment-test-order.html\">order 1.2.0</a>",
            "<li>order – test: <a href=\"deployment-test-order.html\">nomnoml</a>");
    }
}
