package de.kimmlingen.dddlens.domain.deployment;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Concepts of resources")
class ResourceConceptTest {

    @Test
    @DisplayName("describes a workload by image and replicas")
    void shouldDescribeWorkload() {
        final ResourceConcept.Workload workload = new ResourceConcept.Workload(ImageRef.parse("shop/order:1.4"), 1,
            null, null, null, null, null, null, false);

        assertThat(workload.lines()).containsExactly("shop/order:1.4", "1 replica");
        assertThat(workload.withReplicas(3).lines()).containsExactly("shop/order:1.4", "3 replicas");
        assertThat(workload.limits()).isEmpty();
    }

    @Test
    @DisplayName("keeps the keys of resources and selectors in their natural order, whatever order they came in")
    void shouldKeepKeysInStableOrder() {
        final Map<String, String> memoryFirst = new java.util.LinkedHashMap<>();
        memoryFirst.put("memory", "512Mi");
        memoryFirst.put("cpu", "500m");
        final Map<String, String> cpuFirst = new java.util.LinkedHashMap<>();
        cpuFirst.put("cpu", "500m");
        cpuFirst.put("memory", "512Mi");

        for (final Map<String, String> given : List.of(memoryFirst, cpuFirst, Map.of("memory", "512Mi", "cpu",
            "500m"))) {
            final ResourceConcept.Workload workload = new ResourceConcept.Workload(null, 1, given, given, null, null,
                null, Map.of("tier", "web", "app", "order"), false);
            assertThat(workload.limits().keySet()).containsExactly("cpu", "memory");
            assertThat(workload.requests().keySet()).containsExactly("cpu", "memory");
            assertThat(workload.selectorLabels().keySet()).containsExactly("app", "tier");
            assertThat(workload.limits().toString()).isEqualTo("{cpu=500m, memory=512Mi}");
        }
        assertThat(new ResourceConcept.ServiceEndpoint(Map.of("tier", "web", "app", "order"), null).selector()
            .keySet()).containsExactly("app", "tier");
        assertThat(new ResourceConcept.NetworkRule(Map.of("tier", "web", "app", "order"), null, null).selector()
            .keySet()).containsExactly("app", "tier");
        assertThat(new ResourceConcept.CallPermission(Map.of("tier", "web", "app", "order"), null, null, null, null)
            .selector().keySet()).containsExactly("app", "tier");
    }

    @Test
    @DisplayName("describes services, accesses and rules of the connection")
    void shouldDescribeNetwork() {
        assertThat(new ResourceConcept.ServiceEndpoint(Map.of("app", "order"), List.of(
            new ResourceConcept.ServicePort("http", 80, "8080"), new ResourceConcept.ServicePort(null, 9000, null)))
            .lines()).containsExactly("ports 80→8080, 9000");
        assertThat(new ResourceConcept.Access(ResourceConcept.AccessKind.INGRESS, List.of("shop.example.com"),
            List.of(new ResourceConcept.AccessRule("/orders", false, "order", "80", null),
                new ResourceConcept.AccessRule(null, false, "order", "80", null)), null, null, null).lines())
            .containsExactly("shop.example.com", "/orders, /");
        assertThat(new ResourceConcept.Access(ResourceConcept.AccessKind.GATEWAY_ROUTE, null, null, "shop-gateway",
            null, null).lines()).containsExactly("gateway shop-gateway");
        assertThat(new ResourceConcept.ConnectionRule("payment", new ResourceConcept.Retries(3, "5xx"),
            Duration.ofSeconds(2), "STRICT", null).lines()).containsExactly("payment",
                "3 retries, timeout 2s, mTLS strict");
        assertThat(new ResourceConcept.ConnectionRule(null, null, null, null, null).lines()).isEmpty();
    }

    @Test
    @DisplayName("shortens long values of a configuration and never keeps values of a secret")
    void shouldShortenAndHide() {
        final ResourceConcept.ConfigSource config = new ResourceConcept.ConfigSource(Map.of("a", "x".repeat(300),
            "b", "1"));

        assertThat(config.keys().get("a")).hasSize(ResourceConcept.ConfigSource.LONGEST_VALUE + 1).endsWith("…");
        assertThat(config.lines()).containsExactly("2 keys");
        assertThat(new ResourceConcept.SecretRef(List.of("password", "user", "password"), null).keys())
            .containsExactly("password", "user");
        assertThat(new ResourceConcept.SecretRef(List.of("token"), Map.of("token", "vault/shop/token")).lines())
            .containsExactly("1 key from a vault");
        final Map<String, String> vault = Map.of("store", "default");
        assertThat(new ResourceConcept.SecretRef(List.of(), vault, 2).lines())
            .containsExactly("all keys of 2 entries from a vault");
        assertThat(new ResourceConcept.SecretRef(List.of("token"), vault, 1).lines())
            .containsExactly("1 key and all keys of 1 entry from a vault");
        assertThatThrownBy(() -> new ResourceConcept.SecretRef(null, null, -1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("puts every concept into its group")
    void shouldGroupConcepts() {
        assertThat(new ResourceConcept.Scaling("a", 1, 2).group()).isEqualTo(ResourceGroup.WORKLOAD);
        assertThat(new ResourceConcept.Storage("a", null, null).group()).isEqualTo(ResourceGroup.WORKLOAD);
        assertThat(new ResourceConcept.ServiceEndpoint(null, null).group()).isEqualTo(ResourceGroup.ACCESS);
        assertThat(new ResourceConcept.SecretRef(null, null).group()).isEqualTo(ResourceGroup.CONFIGURATION);
        assertThat(new ResourceConcept.ExternalAccess(null, null, null).group()).isEqualTo(ResourceGroup.NETWORK);
        assertThat(new ResourceConcept.Described(null, null, null).group()).isEqualTo(ResourceGroup.OTHER);
        assertThat(ResourceGroup.OBSERVATION.label()).isEqualTo("observation");
    }

    @Test
    @DisplayName("describes the other concepts in at most two lines")
    void shouldDescribeOthers() {
        assertThat(new ResourceConcept.Storage("data", "1Gi", "/data").lines()).containsExactly("1Gi", "/data");
        assertThat(new ResourceConcept.Scaling("order", 2, null).lines()).containsExactly("2–? replicas");
        assertThat(new ResourceConcept.NetworkRule(null, List.of("a"), null).lines()).containsExactly("1 in, 0 out");
        assertThat(new ResourceConcept.CallPermission(null, List.of("shop/shipping"), null, null, null).lines())
            .containsExactly("allow from shop/shipping");
        assertThat(new ResourceConcept.ExternalAccess(List.of("api.example.com"), null, "external").lines())
            .containsExactly("api.example.com");
        assertThat(new ResourceConcept.Described(List.of("a", "b", "c"), null, null).lines()).containsExactly("a", "b");
    }
}
