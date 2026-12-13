package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Checks of deliveries")
class DeliveryCheckTest {

    private final DeliveryCheck check = new DeliveryCheck();

    private static Delivery delivery(final String definition, final String namespace, final Resource... resources) {
        return new Delivery(definition, new Delivery.ChartSource("r", null, "main", "", "charts/order", "", "", ""),
            null, namespace, "test", null, null, Delivery.Rendering.RENDERED, null, List.of(resources));
    }

    @Test
    @DisplayName("reports missing references, charts delivered twice and files of values nobody uses")
    void shouldCheckDefinitions() {
        final DeliveryDefinition definition = new DeliveryDefinition("order-test", DeliveryDefinition.Kind.SINGLE,
            null, null, null, null, new DeliveryDefinition.Origin("r", "main", "apps/order.yaml", 4), null);

        assertThat(check.missing(definition, "the branch dev of r", "no such branch").message())
            .isEqualTo("The definition order-test refers to the branch dev of r, which does not exist: no such"
                + " branch");
        assertThat(check.missing(definition, "x", "").subject()).isEqualTo("order-test (apps/order.yaml:4)");
        assertThat(check.duplicates(List.of(delivery("a", "shop"), delivery("b", "shop"), delivery("c", "other"))))
            .singleElement().satisfies(finding -> assertThat(finding.message()).contains("a and b"));
        final Delivery prod = new Delivery("d", new Delivery.ChartSource("r", null, "main", "", "charts/order", "", "",
            ""), null, "shop", "prod", null, null, Delivery.Rendering.RENDERED, null, List.of());
        assertThat(check.duplicates(List.of(delivery("a", "shop"), prod))).as("the same namespace elsewhere")
            .isEmpty();
        assertThat(check.notDelivered(List.of("r|env/values-test.yaml", "r|env/values-prod.yaml", "r|env/README.yaml"),
            Set.of("r|env/values-test.yaml"))).extracting(SystemFinding::subject)
            .containsExactly("env/values-prod.yaml");
    }

    @Test
    @DisplayName("reports workloads without limits, probes or fixed image and services without workload")
    void shouldCheckRendered() {
        final Resource bare = new Resource("Deployment", "apps", "order", "shop", null, null, null,
            new ResourceConcept.Workload(ImageRef.parse("example/order"), 1, null, null, null, null, null,
                Map.of("app", "order"), false), "order");
        final Resource complete = new Resource("Job", "batch", "migrate", "shop", null, null, null,
            new ResourceConcept.Workload(ImageRef.parse("example/migrate:1"), null, Map.of("memory", "1Gi"), null,
                null, null, null, null, true), null);
        final Resource lost = new Resource("Service", "", "other", "shop", null, null, null,
            new ResourceConcept.ServiceEndpoint(Map.of("app", "other"), null), null);
        final Resource found = new Resource("Service", "", "order", "shop", null, null, null,
            new ResourceConcept.ServiceEndpoint(Map.of("app", "order"), null), null);

        assertThat(check.rendered(delivery("order-test", "shop", bare, complete, lost, found)))
            .extracting(SystemFinding::category).containsExactly(SystemFinding.Category.WORKLOAD_WITHOUT_LIMITS,
                SystemFinding.Category.WORKLOAD_WITHOUT_PROBES, SystemFinding.Category.IMAGE_WITHOUT_FIXED_STATE,
                SystemFinding.Category.SERVICE_WITHOUT_WORKLOAD);
    }
}
