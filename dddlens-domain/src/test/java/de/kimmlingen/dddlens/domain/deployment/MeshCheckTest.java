package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.adapter.ClientResilience;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MeshCheckTest {

    private static final MeshCheck MESH = new MeshCheck();

    private static final Delivery.ChartSource CHART = new Delivery.ChartSource("https://git.example.com/c", null,
        "main", "abc", "charts/order", "", "", "");

    private static final ClientResilience RETRYING = new ClientResilience(3, Duration.ofSeconds(2));

    private static Resource workload(final String application) {
        return new Resource("Deployment", "apps", application, "shop", null, null, null,
            new ResourceConcept.Workload(new ImageRef(null, application, "1", null), 1, null, null, null, null,
                null, Map.of("app", application), false), application);
    }

    private static Resource service(final String application) {
        return new Resource("Service", "", application, "shop", null, null, null, new ResourceConcept.ServiceEndpoint(
            Map.of("app", application), List.of(new ResourceConcept.ServicePort("http", 80, "8080"))), application);
    }

    private static Resource resource(final String kind, final String name, final ResourceConcept concept) {
        return new Resource(kind, "networking.istio.io", name, "shop", null, null, null, concept, "order");
    }

    private static MeshCheck.Result check(final List<MeshCheck.Call> calls, final Resource... rules) {
        final List<Resource> resources = new ArrayList<>(List.of(workload("order"), service("order"),
            workload("payment"), service("payment")));
        resources.addAll(List.of(rules));
        return MESH.check(List.of(new Delivery("shop-test", CHART, List.of(), "shop", "test", null, List.of(
            "order", "payment"), Delivery.Rendering.RENDERED, null, resources)), calls);
    }

    private static List<SystemFinding.Category> categories(final MeshCheck.Result result) {
        return result.findings().stream().map(SystemFinding::category).toList();
    }

    @Test
    @DisplayName("notes the rules of the connection and finds retries and time limits set twice")
    void shouldFindRetriesAndTimeoutsSetTwice() {
        final Resource rule = resource("VirtualService", "payment", new ResourceConcept.ConnectionRule(
            "payment.shop.svc.cluster.local", new ResourceConcept.Retries(3, null), Duration.ofSeconds(5), null,
            null));

        final MeshCheck.Result twice = check(List.of(new MeshCheck.Call("order", "payment", List.of(), RETRYING)),
            rule);
        final MeshCheck.Result once = check(List.of(new MeshCheck.Call("order", "payment", null, null)), rule);

        assertThat(twice.rules()).singleElement().satisfies(found -> {
            assertThat(found.kind()).isEqualTo(MeshCheck.Kind.CONNECTION);
            assertThat(found.text()).isEqualTo("3 retries, timeout 5s");
            assertThat(found.resource()).isEqualTo("VirtualService/payment");
            assertThat(found.environment()).isEqualTo("test");
        });
        assertThat(categories(twice)).containsExactly(SystemFinding.Category.RETRY_DUPLICATED,
            SystemFinding.Category.TIMEOUT_DUPLICATED);
        assertThat(twice.findings().getFirst().message()).contains("3 times", "VirtualService/payment");
        assertThat(once.findings()).isEmpty();
        assertThat(once.rules()).hasSize(1);
    }

    @Test
    @DisplayName("checks permissions to call of the mesh against the calls from the code")
    void shouldCheckThePermissionsToCall() {
        final Resource allowing = resource("AuthorizationPolicy", "payment", new ResourceConcept.CallPermission(Map
            .of("app", "payment"), List.of("principal cluster.local/ns/shop/sa/order"), null, null, "ALLOW"));
        final Resource other = resource("AuthorizationPolicy", "payment", new ResourceConcept.CallPermission(Map
            .of("app", "payment"), List.of("principal cluster.local/ns/shop/sa/web"), null, null, "ALLOW"));
        final List<MeshCheck.Call> calls = List.of(new MeshCheck.Call("order", "payment", null, null));

        final MeshCheck.Result allowed = check(calls, allowing);
        final MeshCheck.Result denied = check(calls, other);
        final MeshCheck.Result namespace = check(calls, resource("AuthorizationPolicy", "payment",
            new ResourceConcept.CallPermission(Map.of("app", "payment"), List.of("namespace shop"), null, null,
                null)));

        assertThat(allowed.findings()).isEmpty();
        assertThat(allowed.rules()).singleElement().satisfies(rule -> assertThat(rule.kind()).isEqualTo(
            MeshCheck.Kind.PERMISSION));
        assertThat(categories(denied)).containsExactly(SystemFinding.Category.CALL_WITHOUT_PERMISSION);
        assertThat(namespace.findings()).isEmpty();
    }

    @Test
    @DisplayName("checks rules of the network in both directions")
    void shouldCheckTheNetworkInBothDirections() {
        final Resource egress = resource("NetworkPolicy", "order", new ResourceConcept.NetworkRule(Map.of("app",
            "order"), null, List.of("pods app=payment")));
        final Resource closed = resource("NetworkPolicy", "payment", new ResourceConcept.NetworkRule(Map.of("app",
            "payment"), List.of("pods app=web"), null));
        final List<MeshCheck.Call> calls = List.of(new MeshCheck.Call("order", "payment", null, null));

        final MeshCheck.Result open = check(calls, egress);
        final MeshCheck.Result blocked = check(calls, closed);
        final MeshCheck.Result unused = check(List.of(), egress);
        final MeshCheck.Result elsewhere = check(List.of(new MeshCheck.Call("order", "billing", null, null)),
            egress);

        assertThat(open.findings()).isEmpty();
        assertThat(open.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.kind()).isEqualTo(MeshCheck.Kind.NETWORK);
            assertThat(rule.text()).isEqualTo("pods app=payment");
        });
        assertThat(categories(blocked)).containsExactly(SystemFinding.Category.CALL_WITHOUT_PERMISSION);
        assertThat(categories(unused)).containsExactly(SystemFinding.Category.PERMISSION_WITHOUT_CALL);
        assertThat(unused.findings().getFirst().participant()).isEqualTo("order");
        assertThat(categories(elsewhere)).containsExactly(SystemFinding.Category.PERMISSION_WITHOUT_CALL);
        assertThat(elsewhere.rules()).hasSize(1);
    }

    @Test
    @DisplayName("notes permissions for hosts outside and finds those no code calls")
    void shouldCheckHostsOutside() {
        final Resource entry = resource("ServiceEntry", "tax", new ResourceConcept.ExternalAccess(List.of(
            "tax.example.org"), List.of("443/HTTPS"), "MESH_EXTERNAL"));

        final MeshCheck.Result called = check(List.of(new MeshCheck.Call("order", "Tax", List.of("tax.example.org"),
            null)), entry);
        final MeshCheck.Result uncalled = check(List.of(new MeshCheck.Call("order", "payment", null, null)), entry);
        final MeshCheck.Result planned = MESH.check(List.of(new Delivery("shop-test", CHART, List.of(), "shop",
            "test", null, List.of("order"), Delivery.Rendering.NOT_RENDERED, null, List.of(entry))), List.of());

        assertThat(called.findings()).isEmpty();
        assertThat(called.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.kind()).isEqualTo(MeshCheck.Kind.EXTERNAL);
            assertThat(rule.text()).isEqualTo("tax.example.org 443/HTTPS");
            assertThat(rule.to()).isEqualTo("Tax");
        });
        assertThat(categories(uncalled)).containsExactly(SystemFinding.Category.PERMISSION_WITHOUT_CALL);
        assertThat(planned.rules()).isEmpty();
        assertThat(planned.findings()).isEmpty();
    }
}
