package de.kimmlingen.dddlens.domain.deployment;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Model of the deliveries")
class DeploymentModelTest {

    private static final Delivery.ChartSource CHART = new Delivery.ChartSource("https://git.example.com/charts",
        null, "main", "abc", "charts/order", "order", "1.0.0", "1.4.0");

    private static Resource resource(final String kind, final String name, final ResourceConcept concept) {
        return new Resource(kind, null, name, "shop-test", Map.of("app", name), List.of("ConfigMap/b",
            "ConfigMap/a", "ConfigMap/a"), "templates/x.yaml", concept, null);
    }

    @Test
    @DisplayName("sorts resources by what they mean: workloads first, unknown kinds last")
    void shouldSortResources() {
        final Resource config = resource("ConfigMap", "order", new ResourceConcept.ConfigSource(null));
        final Resource workload = resource("Deployment", "order", new ResourceConcept.Workload(null, null, null,
            null, null, null, null, null, false));
        final Resource unknown = resource("Thing", "order", null);
        final Resource service = resource("Service", "order", new ResourceConcept.ServiceEndpoint(null, null));
        final Delivery delivery = new Delivery("order-test", CHART, null, "shop-test", "test", null,
            List.of("order", "order"), Delivery.Rendering.RENDERED, null, List.of(unknown, config, service,
                workload));

        assertThat(delivery.resources()).containsExactly(workload, service, config, unknown);
        assertThat(delivery.applications()).containsExactly("order");
        assertThat(delivery.release()).isEqualTo("order-test");
        assertThat(delivery.id()).isEqualTo("test/order-test/charts/order");
        assertThat(delivery.delivers("order")).isTrue();
        assertThat(workload.references()).containsExactly("ConfigMap/a", "ConfigMap/b");
        assertThat(workload.key()).isEqualTo("Deployment/order");
        assertThat(workload.assignedTo("order").application()).isEqualTo("order");
        assertThat(unknown.group()).isEqualTo(ResourceGroup.OTHER);
        assertThat(unknown.withConcept(new ResourceConcept.Described(null, null, ResourceGroup.OBSERVATION)).group())
            .isEqualTo(ResourceGroup.OBSERVATION);
    }

    @Test
    @DisplayName("finds the deliveries of an application in an environment")
    void shouldFindDeliveries() {
        final Delivery test = new Delivery("order-test", CHART, null, "shop-test", "test", null, List.of("order"),
            Delivery.Rendering.RENDERED, null, null);
        final Delivery prod = new Delivery("order-prod", CHART, null, "shop-prod", "prod", null, List.of("order"),
            Delivery.Rendering.NOT_RENDERED, "error", null);
        final DeploymentModel model = new DeploymentModel(null, List.of(new Environment("test", null, null, null),
            new Environment("prod", null, null, null)), List.of(test, prod), null, null, null, null);

        assertThat(model.isEmpty()).isFalse();
        assertThat(model.environments()).extracting(Environment::id).containsExactly("prod", "test");
        assertThat(model.deliveries("test", "order")).containsExactly(test);
        assertThat(model.deliveries("test", "shipping")).isEmpty();
        assertThat(model.environment("prod")).isPresent();
        assertThat(model.withDeliveries(List.of()).deliveries()).isEmpty();
        assertThat(model.withAnalyses(null, null, null).deliveries()).hasSize(2);
        assertThat(DeploymentModel.NONE.isEmpty()).isTrue();
        assertThat(prod.with(List.of("x"), null).applications()).containsExactly("x");
        assertThat(prod.rendered(Delivery.Rendering.RENDERED, null, null).message()).isEmpty();
    }

    @Test
    @DisplayName("needs a definition, an environment and a kind")
    void shouldRefuseIncomplete() {
        assertThatThrownBy(() -> new Delivery("a", CHART, null, null, " ", null, null, Delivery.Rendering.RENDERED,
            null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> resource(" ", "a", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Environment(" ", null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceIcon(" ", ResourceIcon.Origin.OWN, "", null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("names sprites of icons after the kind")
    void shouldNameSprites() {
        final ResourceIcon icon = new ResourceIcon("HorizontalPodAutoscaler", ResourceIcon.Origin.OFFICIAL,
            "<svg/>", null, null);

        assertThat(icon.spriteName()).isEqualTo("res_horizontalpodautoscaler");
        assertThat(icon.svgSmall()).isEqualTo("<svg/>");
        assertThat(icon.sprite()).isEmpty();
    }

    @Test
    @DisplayName("reaches repositories over the longest matching mapping")
    void shouldMapRepositories() {
        final DeploymentSettings settings = new DeploymentSettings(List.of(new DeploymentSettings.Source("repo",
            null, null, null)), List.of(new DeploymentSettings.RepositoryMapping("https://git.example.com/",
                "file:///mirror/"), new DeploymentSettings.RepositoryMapping("https://git.example.com/shop/",
                    "/local/shop/")), new EnvironmentNaming(Pattern.compile("(?<stage>.*)"), null), null, null,
            null, Map.of("order", new DeploymentSettings.Hints(List.of("order"), null)));

        assertThat(settings.reach("https://git.example.com/shop/charts")).isEqualTo("/local/shop/charts");
        assertThat(settings.reach("https://git.example.com/other")).isEqualTo("file:///mirror/other");
        assertThat(settings.reach("https://elsewhere/x")).isEqualTo("https://elsewhere/x");
        assertThat(settings.enabled()).isTrue();
        assertThat(settings.any()).isTrue();
        assertThat(settings.timeout()).isEqualTo(Duration.ofSeconds(60));
        assertThat(settings.sources().getFirst().ref()).isEqualTo("main");
        assertThat(settings.hints("order")).isPresent();
        assertThat(DeploymentSettings.NONE.any()).isFalse();
        assertThat(new DeploymentSettings.ChartEnvironment("test", null, null).namespace()).isEqualTo("test");
        assertThatThrownBy(() -> new DeploymentSettings.ChartSetting(" ", null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
