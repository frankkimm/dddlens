package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Assignment of deliveries to applications")
class DeploymentAssignmentTest {

    private static final DeliveryDefinition.Origin ORIGIN = new DeliveryDefinition.Origin("r", "main", "a.yaml", 1);

    private static Resource workload(final String name, final String image, final Map<String, String> labels) {
        return new Resource("Deployment", "apps", name, "shop", labels, null, null, new ResourceConcept.Workload(
            ImageRef.parse(image), 1, null, null, null, null, null, labels, false), null);
    }

    private static Resource service(final String name, final Map<String, String> selector) {
        return new Resource("Service", "", name, "shop", null, null, null,
            new ResourceConcept.ServiceEndpoint(selector, null), null);
    }

    private static Delivery delivery(final String chart, final Resource... resources) {
        return new Delivery("shop-test", new Delivery.ChartSource("r", null, "main", "", chart, "", "", ""), null,
            "shop", "test", null, null, Delivery.Rendering.RENDERED, null, List.of(resources));
    }

    @Test
    @DisplayName("splits a chart with two applications by image and lets services follow their workload")
    void shouldSplitChart() {
        final DeploymentAssignment assignment = new DeploymentAssignment(List.of("order", "payment"), null, null);

        final DeploymentAssignment.Result result = assignment.assign(List.of(delivery("charts/shop",
            workload("order", "example/order:1", Map.of("tier", "a")),
            workload("pay", "example/payment:2", Map.of("tier", "b")), service("pay-svc", Map.of("tier", "b")),
            new Resource("ConfigMap", "", "pay", "shop", null, null, null, null, null))));

        final Delivery delivery = result.deliveries().getFirst();
        assertThat(delivery.applications()).containsExactly("order", "payment");
        assertThat(delivery.resources()).extracting(resource -> resource.key() + "=" + resource.application())
            .containsExactly("Deployment/order=order", "Deployment/pay=payment", "Service/pay-svc=payment",
                "ConfigMap/pay=payment");
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("prefers the workspace, then the catalogue, then names, and reports ambiguous and missing ones")
    void shouldPreferHintsAndReport() {
        final Catalog catalog = new Catalog(List.of(new CatalogEntry(CatalogEntry.Kind.COMPONENT, "billing", null,
            null, null, null, null, null, null, null, new CatalogEntry.Assignment(List.of("example/invoice"), null,
                null, null), null, null, null, null)), Map.of("billing", "billing"));
        final DeploymentAssignment assignment = new DeploymentAssignment(List.of("order", "billing", "order-v2"),
            Map.of("order", new DeploymentSettings.Hints(List.of("legacy/shop-order"), null)), catalog);

        final DeploymentAssignment.Result result = assignment.assign(List.of(delivery("charts/x",
            workload("a", "legacy/shop-order:1", Map.of()), workload("b", "example/invoice:1", Map.of()),
            workload("c", "example/unknown:1", Map.of()), workload("order-v2", "example/order:1",
                Map.of("app", "order")))));

        assertThat(result.deliveries().getFirst().resources()).extracting(Resource::application)
            .containsExactly("order", "billing", null, null);
        assertThat(result.findings()).extracting(SystemFinding::category).containsExactlyInAnyOrder(
            SystemFinding.Category.DEPLOYMENT_UNASSIGNED, SystemFinding.Category.DEPLOYMENT_AMBIGUOUS);
        assertThat(result.findings()).extracting(SystemFinding::message)
            .anyMatch(message -> message.contains("order, order-v2"));
    }

    @Test
    @DisplayName("assigns a chart named in the workspace and finds candidates before rendering")
    void shouldUseCharts() {
        final DeploymentAssignment assignment = new DeploymentAssignment(List.of("order"),
            Map.of("order", new DeploymentSettings.Hints(null, List.of("charts/backend"))), null);

        assertThat(assignment.assign(List.of(delivery("charts/backend", new Resource("ConfigMap", "", "x", "shop",
            null, null, null, null, null)))).deliveries().getFirst().applications()).containsExactly("order");
        assertThat(assignment.candidate(new DeliveryDefinition("backend-test", DeliveryDefinition.Kind.SINGLE,
            List.of(new DeliveryDefinition.Source("r", "main", "charts/backend", null, false, null)), null, null,
            null, ORIGIN, null))).isTrue();
        assertThat(assignment.candidate(new DeliveryDefinition("order-test", DeliveryDefinition.Kind.SINGLE,
            List.of(), null, null, null, ORIGIN, null))).isTrue();
        assertThat(assignment.candidate(new DeliveryDefinition("foreign", DeliveryDefinition.Kind.SINGLE,
            List.of(new DeliveryDefinition.Source("r", "main", "charts/other", null, false, null)), null, null,
            null, ORIGIN, null))).isFalse();
    }
}
