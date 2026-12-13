package de.kimmlingen.dddlens.adapter.out.deployment;

import de.kimmlingen.dddlens.adapter.out.deployment.argocd.ArgoCdExtension;
import de.kimmlingen.dddlens.adapter.out.deployment.helm.HelmExtension;
import de.kimmlingen.dddlens.adapter.out.deployment.istio.IstioExtension;
import de.kimmlingen.dddlens.adapter.out.deployment.kubernetes.KubernetesExtension;
import de.kimmlingen.dddlens.adapter.out.deployment.openshift.OpenShiftExtension;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceGroup;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import de.kimmlingen.dddlens.spi.deployment.ResourceDocument;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Renders the chart of the fixtures for production and interprets every resource with the extensions of the module.
 */
@DisplayName("Interpretation of the rendered resources")
class InterpretationTest {

    private static final Path CHART = Fixtures.ROOT.resolve("repositories/charts/main/charts/order");

    private static final List<DeploymentExtension> EXTENSIONS = List.of(new KubernetesExtension(),
        new OpenShiftExtension(), new IstioExtension());

    private static final Map<String, ConceptFact> CONCEPTS = new LinkedHashMap<>();

    @BeforeAll
    static void render() {
        final RenderResult rendered = new HelmExtension().render(new ChartRequest(CHART, List.of(CHART.resolve(
            "values.yaml"), Fixtures.ROOT.resolve("repositories/shop-deploy/main/env/prod/values-order.yaml")),
            "order-prod", "shop-prod", Duration.ofSeconds(60), null));
        assertThat(rendered.successful()).as(rendered.message()).isTrue();
        for (final YamlDocuments.Document document : YamlDocuments.read(rendered.manifests())) {
            final ResourceDocument resource = new ResourceDocument(YamlDocuments.text(document.content(),
                "apiVersion"), YamlDocuments.text(document.content(), "kind"), YamlDocuments.text(document
                    .content(), "metadata", "name"), null, document.content(), null);
            final Optional<ConceptFact> concept = EXTENSIONS.stream().map(extension -> extension.interpret(
                resource)).flatMap(Optional::stream).findFirst();
            CONCEPTS.put(resource.kind() + "/" + resource.name(), concept.orElse(null));
        }
    }

    private static <T> T concept(final String key, final Class<T> type) {
        assertThat(CONCEPTS).containsKey(key);
        return type.cast(CONCEPTS.get(key).concept());
    }

    @Test
    @DisplayName("interprets every rendered kind")
    void shouldInterpretEveryKind() {
        assertThat(CONCEPTS).allSatisfy((key, concept) -> assertThat(concept).as(key).isNotNull());
        assertThat(CONCEPTS.keySet()).contains("Deployment/order-prod", "Service/order-prod", "Ingress/order-prod",
            "Route/order-prod-management", "ConfigMap/order-prod-config", "Secret/order-prod-db",
            "ExternalSecret/order-prod-api-key", "HorizontalPodAutoscaler/order-prod", "PodDisruptionBudget/order-prod",
            "Job/order-prod-migrate", "NetworkPolicy/order-prod", "ServiceMonitor/order-prod",
            "PrometheusRule/order-prod", "VirtualService/order-prod-payment", "DestinationRule/order-prod-payment",
            "AuthorizationPolicy/order-prod", "ServiceEntry/order-prod-tax", "PeerAuthentication/default",
            "Gateway/order-prod", "VirtualService/order-prod");
    }

    @Test
    @DisplayName("reads workloads with image, replicas, limits, probes, environment and references")
    void shouldReadWorkload() {
        final ResourceConcept.Workload workload = concept("Deployment/order-prod", ResourceConcept.Workload.class);

        assertThat(workload.image().nameWithState()).isEqualTo("example/order:1.4.0");
        assertThat(workload.replicas()).isEqualTo(3);
        assertThat(workload.limits()).containsEntry("memory", "512Mi");
        assertThat(workload.probes()).extracting(ResourceConcept.Probe::kind).containsExactly("liveness",
            "readiness");
        assertThat(workload.environment()).extracting(ResourceConcept.EnvironmentEntry::name)
            .contains("QUARKUS_REST_CLIENT_PAYMENT_URL", "ORDER_REGION", "ORDER_DB_PASSWORD");
        assertThat(CONCEPTS.get("Deployment/order-prod").references()).containsExactly("Secret/order-prod-db",
            "ConfigMap/order-prod-config");
        assertThat(concept("Job/order-prod-migrate", ResourceConcept.Workload.class).job()).isTrue();
    }

    @Test
    @DisplayName("reads accesses from ingresses, routes and routes through gateways")
    void shouldReadAccess() {
        final ResourceConcept.Access ingress = concept("Ingress/order-prod", ResourceConcept.Access.class);
        final ResourceConcept.Access route = concept("Route/order-prod-management", ResourceConcept.Access.class);
        final ResourceConcept.Access gateway = concept("VirtualService/order-prod", ResourceConcept.Access.class);

        assertThat(ingress.hosts()).containsExactly("shop.example.com");
        assertThat(ingress.rules()).extracting(ResourceConcept.AccessRule::path).containsExactly("/orders", "/q/",
            "/reports");
        assertThat(route.kind()).isEqualTo(ResourceConcept.AccessKind.ROUTE);
        assertThat(route.rules()).singleElement().extracting(ResourceConcept.AccessRule::path).isEqualTo("/q/");
        assertThat(gateway.kind()).isEqualTo(ResourceConcept.AccessKind.GATEWAY_ROUTE);
        assertThat(gateway.gateway()).isEqualTo("order-prod");
    }

    @Test
    @DisplayName("reads the rules of network and mesh")
    void shouldReadMesh() {
        final ResourceConcept.ConnectionRule payment = concept("VirtualService/order-prod-payment",
            ResourceConcept.ConnectionRule.class);

        assertThat(payment.host()).isEqualTo("payment");
        assertThat(payment.retries().attempts()).isEqualTo(3);
        assertThat(payment.timeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(concept("DestinationRule/order-prod-payment", ResourceConcept.ConnectionRule.class).tls())
            .isEqualTo("ISTIO_MUTUAL");
        assertThat(concept("AuthorizationPolicy/order-prod", ResourceConcept.CallPermission.class).from())
            .containsExactly("principal cluster.local/ns/shop-prod/sa/web");
        assertThat(concept("ServiceEntry/order-prod-tax", ResourceConcept.ExternalAccess.class).hosts())
            .containsExactly("tax.example.org");
        assertThat(concept("NetworkPolicy/order-prod", ResourceConcept.NetworkRule.class).egress())
            .containsExactly("pods app=payment");
        assertThat(concept("PeerAuthentication/default", ResourceConcept.Described.class).group())
            .isEqualTo(ResourceGroup.NETWORK);
    }

    @Test
    @DisplayName("reads configurations and secrets without their values")
    void shouldReadConfiguration() {
        assertThat(concept("ConfigMap/order-prod-config", ResourceConcept.ConfigSource.class).keys())
            .containsEntry("ORDER_CURRENCY", "EUR");
        assertThat(concept("Secret/order-prod-db", ResourceConcept.SecretRef.class).keys())
            .containsExactly("password", "user");
        assertThat(concept("ExternalSecret/order-prod-api-key", ResourceConcept.SecretRef.class).store())
            .containsEntry("store", "vault");
        // dataFrom takes over every key of the entry, without naming them
        assertThat(concept("ExternalSecret/order-prod-api-key", ResourceConcept.SecretRef.class).lines())
            .containsExactly("1 key and all keys of 1 entry from a vault");
        assertThat(concept("HorizontalPodAutoscaler/order-prod", ResourceConcept.Scaling.class).max()).isEqualTo(4);
        assertThat(concept("PrometheusRule/order-prod", ResourceConcept.Described.class).described())
            .containsExactly("1 alert: OrderErrors");
    }

    @Test
    @DisplayName("has an icon and a sprite for every kind it interprets and for the sources")
    void shouldHaveIcons() {
        final Set<String> kinds = new TreeSet<>(KubernetesExtension.KINDS);
        kinds.addAll(OpenShiftExtension.KINDS);
        kinds.addAll(IstioExtension.KINDS);
        final List<IconFact> icons = new ArrayList<>();
        EXTENSIONS.forEach(extension -> icons.addAll(extension.icons()));
        icons.addAll(new ArgoCdExtension().icons());
        kinds.addAll(ResourceIcon.SOURCE_KINDS);

        assertThat(icons).extracting(IconFact::kind).containsExactlyInAnyOrderElementsOf(kinds);
        assertThat(icons).allSatisfy(icon -> {
            assertThat(icon.svg()).startsWith("<svg").doesNotContain("<?xml", "sodipodi:namedview");
            assertThat(icon.sprite())
                .startsWith("sprite $res_" + icon.kind().toLowerCase(java.util.Locale.ROOT) + " [48x48/16z]");
        });
        assertThat(icons).filteredOn(icon -> icon.kind().equals("Deployment")).singleElement()
            .extracting(IconFact::origin).isEqualTo(ResourceIcon.Origin.OFFICIAL);
    }

    @Test
    @DisplayName("registers all extensions of the module")
    void shouldRegisterExtensions() {
        assertThat(ServiceLoader.load(DeploymentExtension.class).stream().map(provider -> provider.get().describe()
            .id())).containsExactly("argocd", "helm", "kubernetes", "openshift", "istio");
    }
}
