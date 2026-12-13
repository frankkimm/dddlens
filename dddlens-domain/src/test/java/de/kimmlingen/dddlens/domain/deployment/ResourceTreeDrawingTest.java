package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Drawing of the tree of resources")
class ResourceTreeDrawingTest {

    private static final String CHARTS = "https://git.example.com/shop/charts.git";

    private static DeploymentModel model() {
        final Resource workload = new Resource("Deployment", "apps", "order", "shop-test", null,
            List.of("ConfigMap/order"), "templates/deployment.yaml", new ResourceConcept.Workload(ImageRef.parse(
                "example/order:1.4"), 1, null, null, null, null, null, Map.of("app", "order"), false), "order")
            .at(3);
        final Resource service = new Resource("Service", "", "order", "shop-test", null, null,
            "templates/service.yaml", new ResourceConcept.ServiceEndpoint(Map.of("app", "order"), null), "order");
        final Resource config = new Resource("ConfigMap", "", "order", "shop-test", null, null, null,
            new ResourceConcept.ConfigSource(Map.of("A", "1")), "order");
        final Resource budget = new Resource("PodDisruptionBudget", "policy", "order", "shop-test", null, null, null,
            new ResourceConcept.Described(List.of("at least 1 available"), null, ResourceGroup.OTHER), "order");
        final Resource other = new Resource("Deployment", "apps", "stock", "shop-test", null, null, null, null,
            "stock");
        final Delivery delivery = new Delivery("order-test", new Delivery.ChartSource(CHARTS, null, "main",
            "0123456789ab", "charts/order", "order", "1.2.0", "1.4"), List.of(new Delivery.ValuesSource(CHARTS,
                "main", "0123456789ab", "charts/order/values.yaml", true), new Delivery.ValuesSource(
                    "https://git.example.com/shop/deploy.git", "main", "", "env/test/values.yaml", false)),
            "shop-test", "test", null, List.of("order", "stock"), Delivery.Rendering.RENDERED, null,
            List.of(budget, config, service, workload, other));
        final DeliveryDefinition definition = new DeliveryDefinition("order-test", DeliveryDefinition.Kind.GENERATED,
            null, "shop-test", null, null, new DeliveryDefinition.Origin("https://git.example.com/shop/deploy.git",
                "main", "apps/order.yaml", 1), "shop-root");
        return new DeploymentModel(List.of(definition), null, List.of(delivery), null, null, null, null);
    }

    @Test
    @DisplayName("shows definition, chart and values on the left and the resources of the application in rows")
    void shouldDrawTree() {
        final SystemFinding finding = SystemFinding.of(SystemFinding.Category.WORKLOAD_WITHOUT_LIMITS, "order",
            "test order-test Deployment/order", "no limits");

        final ResourceTreeDrawing drawing = ResourceTreeDrawing.of(model(), "test", "order", List.of(finding));

        assertThat(drawing.id()).isEqualTo("deployment-test-order");
        assertThat(drawing.sources()).extracting(ResourceTreeDrawing.Card::kind).containsExactly("ApplicationSet",
            "Chart", "Values", "Values");
        assertThat(drawing.sources().getFirst().lines()).containsExactly("from shop-root", "apps/order.yaml:1");
        assertThat(drawing.sources().get(1).name()).isEqualTo("order 1.2.0");
        assertThat(drawing.sources().get(1).lines()).containsExactly("charts/order @ main (01234567)");
        assertThat(drawing.sources().get(3).lines()).containsExactly("2. main – missing");
        assertThat(drawing.frames()).singleElement().satisfies(frame -> {
            assertThat(frame.namespace()).isEqualTo("shop-test");
            assertThat(frame.rows()).extracting(ResourceTreeDrawing.Row::group).containsExactly(
                ResourceGroup.WORKLOAD, ResourceGroup.ACCESS, ResourceGroup.CONFIGURATION, ResourceGroup.OTHER);
            final ResourceTreeDrawing.Card deployment = frame.rows().getFirst().cards().getFirst();
            assertThat(deployment.name()).isEqualTo("order");
            assertThat(deployment.findings()).containsExactly("workload-without-limits");
            assertThat(deployment.target().source()).isEqualTo(new SourceLocation(CHARTS, "main", "0123456789ab",
                "charts/order/templates/deployment.yaml", 3));
        });
        assertThat(drawing.edges()).contains(new ResourceTreeDrawing.Edge("shop-test/Service/order",
            "shop-test/Deployment/order", ""), new ResourceTreeDrawing.Edge("shop-test/Deployment/order",
                "shop-test/ConfigMap/order", ""), new ResourceTreeDrawing.Edge("values:order-test:1",
                    "chart:order-test:charts/order", ""));
    }

    @Test
    @DisplayName("zeigt die Prozesse der Anwendung als Karten nach den Quellen, verlinkt auf den Prozess")
    void shouldShowTheProcessesOfTheDelivery() {
        final Map<String, String> processes = new LinkedHashMap<>();
        processes.put("ordering", "Ordering");
        processes.put("returns", "returns");

        final ResourceTreeDrawing drawing = ResourceTreeDrawing.of(model(), "test", "order", List.of(), processes);

        assertThat(drawing.sources()).extracting(ResourceTreeDrawing.Card::kind).containsExactly("ApplicationSet",
            "Chart", "Values", "Values", ResourceTreeDrawing.PROCESS_KIND, ResourceTreeDrawing.PROCESS_KIND);
        assertThat(drawing.sources().get(4)).satisfies(card -> {
            assertThat(card.id()).isEqualTo("process:ordering");
            assertThat(card.name()).isEqualTo("Ordering");
            assertThat(card.lines()).containsExactly("ordering");
            assertThat(card.target()).isEqualTo(new ResourceTreeDrawing.Target(ResourceTreeDrawing.Target.Kind.PROCESS,
                "ordering", null));
        });
        assertThat(drawing.sources().get(5).lines()).isEmpty();
        assertThat(ResourceTreeDrawing.of(model(), "prod", "order", List.of(), processes).isEmpty()).isTrue();
    }

    @Test
    @DisplayName("is empty for an application not delivered in the environment")
    void shouldBeEmpty() {
        assertThat(ResourceTreeDrawing.of(model(), "prod", "order", List.of()).isEmpty()).isTrue();
    }
}
