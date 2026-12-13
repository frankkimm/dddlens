package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeploymentComparisonTest {

    private static Resource workload(final String tag) {
        return new Resource("Deployment", "apps", "order", "shop", null, null, null, new ResourceConcept.Workload(
            new ImageRef(null, "example/order", tag, null), 1, null, null, null, null, null, Map.of("app", "order"),
            false), "order");
    }

    private static Resource service() {
        return new Resource("Service", "", "order", "shop", null, null, null, new ResourceConcept.ServiceEndpoint(
            Map.of("app", "order"), List.of()), "order");
    }

    private static Delivery delivery(final String environment, final String version, final Resource... resources) {
        return new Delivery("order-" + environment, new Delivery.ChartSource("r", null, "main", "abc", "charts/order",
            "order", version, ""), null, "shop", environment, null, List.of("order"), Delivery.Rendering.RENDERED,
            null, List.of(resources));
    }

    private static PropertyValues.EnvironmentValue value(final String environment, final String value,
            final PropertyValues.Source source) {
        return new PropertyValues.EnvironmentValue(environment, null, value, source, "SECRET_KEY", null, null);
    }

    private static DeploymentModel model(final List<Delivery> deliveries, final List<PropertyValues> values) {
        return new DeploymentModel(null, List.of(new Environment("test", List.of("test"), "shop", null),
            new Environment("prod", List.of("prod"), "shop", null)), deliveries, null, values, null, null);
    }

    @Test
    @DisplayName("compares charts, images, values and resources of two environments")
    void shouldCompareTwoEnvironments() {
        final DeploymentModel model = model(List.of(delivery("test", "1.1", workload("2"), service()),
            delivery("prod", "1.0", workload("1"))), List.of(new PropertyValues("order", "shop.url", List.of(
                value("test", "https://test", PropertyValues.Source.FILE), value("prod", "https://prod",
                    PropertyValues.Source.FILE)), null), new PropertyValues("order", "shop.password", List.of(
                        value("test", null, PropertyValues.Source.SECRET), value("prod", null,
                            PropertyValues.Source.SECRET)), null)));

        final List<DeploymentComparison.Difference> differences = DeploymentComparison.compare("order", model,
            "test", model, "prod");

        assertThat(differences).extracting(difference -> difference.aspect() + " " + difference.subject() + " "
            + difference.before() + " -> " + difference.after()).containsExactly(
                "CHART order 1.1 main -> 1.0 main",
                "IMAGE Deployment/order example/order:2 -> example/order:1",
                "VALUE shop.url https://test -> https://prod",
                "RESOURCE Service/order present -> null");
    }

    @Test
    @DisplayName("compares every delivered application per environment between two states")
    void shouldCompareTwoStates() {
        final DeploymentModel before = model(List.of(delivery("test", "1.0", workload("1"))), List.of());
        final DeploymentModel after = model(List.of(delivery("test", "1.0", workload("2")), delivery("prod", "1.0",
            workload("2"))), List.of());

        final List<DeploymentComparison.Difference> differences = DeploymentComparison.compareStates(before, after);

        assertThat(differences).extracting(difference -> difference.environment() + " " + difference.aspect())
            .containsExactly("prod CHART", "prod IMAGE", "prod RESOURCE", "test IMAGE");
        assertThat(DeploymentComparison.compareStates(before, before)).isEmpty();
    }
}
