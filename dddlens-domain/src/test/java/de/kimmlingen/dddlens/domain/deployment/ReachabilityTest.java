package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReachabilityTest {

    private static final Reachability REACHABILITY = new Reachability(List.of("/q/", "/actuator"));

    private static final Delivery.ChartSource CHART = new Delivery.ChartSource("https://git.example.com/c", null,
        "main", "abc", "charts/order", "", "", "");

    private static final Map<String, List<String>> OPERATIONS = Map.of("order", List.of("GET /api/orders",
        "POST /api/orders", "GET /api/orders/{id}", "GET /internal/stats"));

    private static Resource workload(final String application, final Map<String, String> labels) {
        return new Resource("Deployment", "apps", application, "shop", null, null, null,
            new ResourceConcept.Workload(new ImageRef(null, application, "1", null), 1, null, null, null, null,
                null, labels, false), application);
    }

    private static Resource service(final String name, final Map<String, String> selector) {
        return new Resource("Service", "", name, "shop", null, null, null, new ResourceConcept.ServiceEndpoint(
            selector, List.of(new ResourceConcept.ServicePort("http", 80, "8080"))), null);
    }

    private static Resource ingress(final ResourceConcept.AccessRule... rules) {
        return new Resource("Ingress", "networking.k8s.io", "shop", "shop", null, null, null,
            new ResourceConcept.Access(ResourceConcept.AccessKind.INGRESS, List.of("shop.example.com"),
                List.of(rules), null, null, null), null);
    }

    private static Delivery delivery(final String environment, final Resource... resources) {
        return new Delivery("order-" + environment, CHART, List.of(), "shop", environment, null, List.of("order"),
            Delivery.Rendering.RENDERED, null, List.of(resources));
    }

    private static Reachability.Result analyse(final ResourceConcept.AccessRule... rules) {
        return REACHABILITY.analyse(List.of(delivery("test", workload("order", Map.of("app", "order", "tier",
            "web")), service("order", Map.of("app", "order")), ingress(rules))), OPERATIONS);
    }

    @Test
    @DisplayName("follows a prefix through the service to the workload and its operations")
    void shouldFollowAPrefixToTheOperations() {
        final Reachability.Result result = analyse(new ResourceConcept.AccessRule("/api", false, "order", "80",
            null));

        assertThat(result.findings()).isEmpty();
        assertThat(result.reaches()).singleElement().satisfies(reach -> {
            assertThat(reach.application()).isEqualTo("order");
            assertThat(reach.environment()).isEqualTo("test");
            assertThat(reach.access()).isEqualTo("Ingress/shop");
            assertThat(reach.hosts()).containsExactly("shop.example.com");
            assertThat(reach.path()).isEqualTo("/api");
            assertThat(reach.operations()).containsExactly("GET /api/orders", "POST /api/orders",
                "GET /api/orders/{id}");
            assertThat(reach.management()).isFalse();
        });
    }

    @Test
    @DisplayName("rewrites the path of the rule and matches an exact path")
    void shouldRewriteAndMatchExactly() {
        final Reachability.Result rewritten = analyse(new ResourceConcept.AccessRule("/shop", false, "order", null,
            "/internal"));
        final Reachability.Result exact = analyse(new ResourceConcept.AccessRule("/api/orders", true, "order", null,
            null));

        assertThat(rewritten.reaches().getFirst().operations()).containsExactly("GET /internal/stats");
        assertThat(exact.reaches().getFirst().operations()).containsExactly("GET /api/orders", "POST /api/orders");
        assertThat(Reachability.reaches(false, "/api/", "/apiary")).isFalse();
    }

    @Test
    @DisplayName("reports management endpoints reachable from outside")
    void shouldReportManagementEndpoints() {
        final Reachability.Result all = analyse(new ResourceConcept.AccessRule("/", false, "order", null, null));
        final Reachability.Result health = analyse(new ResourceConcept.AccessRule("/q/health", true, "order", null,
            null));
        final Reachability.Result api = analyse(new ResourceConcept.AccessRule("/api", false, "order", null, null));

        assertThat(all.reaches().getFirst().management()).isTrue();
        assertThat(all.reaches().getFirst().operations()).hasSize(4);
        assertThat(all.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.MANAGEMENT_ENDPOINT_EXPOSED);
        assertThat(health.findings()).extracting(SystemFinding::participant).containsExactly("order");
        assertThat(api.findings()).isEmpty();
    }

    @Test
    @DisplayName("reports an access whose service or workloads are missing")
    void shouldReportAccessWithoutEndpoint() {
        final Reachability.Result missing = analyse(new ResourceConcept.AccessRule("/api", false, "payment", null,
            null));
        final Reachability.Result unnamed = analyse(new ResourceConcept.AccessRule("/api", false, null, null,
            null));
        final Reachability.Result unselected = REACHABILITY.analyse(List.of(delivery("test", workload("order",
            Map.of("app", "billing")), service("order", Map.of("app", "order")), ingress(
                new ResourceConcept.AccessRule("/api", false, "order", null, null)))), OPERATIONS);
        final Reachability.Result notRendered = REACHABILITY.analyse(List.of(new Delivery("order-dev", CHART,
            List.of(), "shop", "dev", null, List.of("order"), Delivery.Rendering.NOT_RENDERED, null, List.of(
                ingress(new ResourceConcept.AccessRule("/api", false, "payment", null, null))))), OPERATIONS);

        assertThat(missing.reaches()).isEmpty();
        assertThat(missing.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.ACCESS_WITHOUT_ENDPOINT);
        assertThat(missing.findings().getFirst().message()).contains("the service payment");
        assertThat(unnamed.findings().getFirst().message()).contains("no service");
        assertThat(unselected.findings()).hasSize(1);
        assertThat(notRendered.findings()).isEmpty();
    }
}
