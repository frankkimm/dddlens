package de.kimmlingen.dddlens.domain.deployment;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Anordnung der Umgebungen")
class EnvironmentGroupsTest {

    private static Environment environment(final String id, final String cluster) {
        return new Environment(id, List.of(id), "shop-" + id, cluster);
    }

    private static DeploymentModel model(final List<Environment> environments) {
        return new DeploymentModel(null, environments, null, null, null, null, null);
    }

    private static List<Environment> named(final String... ids) {
        final List<Environment> result = new ArrayList<>();
        for (final String id : ids) {
            result.add(environment(id, null));
        }
        return result;
    }

    @Test
    @DisplayName("dreht die Tabellen erst ab acht Umgebungen")
    void shouldTurnFromTheThresholdOn() {
        assertThat(EnvironmentGroups.of(model(named("a", "b", "c", "d", "e", "f", "g"))).rotated()).isFalse();
        assertThat(EnvironmentGroups.of(model(named("a", "b", "c", "d", "e", "f", "g", "h"))).rotated()).isTrue();
        assertThat(EnvironmentGroups.of(DeploymentModel.NONE).groups()).isEmpty();
    }

    @Test
    @DisplayName("gruppiert nach Namensanfang, Einzelne kommen zu den weiteren Umgebungen")
    void shouldGroupByPrefix() {
        final EnvironmentGroups groups = EnvironmentGroups.of(model(named("dev-a", "dev-b", "dev-c", "test-1",
            "test-2", "prod-eu", "prod-us", "staging", "demo-x")));

        assertThat(groups.rotated()).isTrue();
        assertThat(groups.basis()).isEqualTo(EnvironmentGroups.Basis.PREFIX);
        assertThat(groups.grouped()).isTrue();
        assertThat(groups.groups()).extracting(EnvironmentGroups.Group::name, EnvironmentGroups.Group::environments)
            .containsExactly(tuple("dev", List.of("dev-a", "dev-b", "dev-c")), tuple("prod", List.of("prod-eu",
                "prod-us")), tuple("test", List.of("test-1", "test-2")), tuple(null, List.of("demo-x", "staging")));
        assertThat(groups.groupOf("staging").name()).isNull();
    }

    @Test
    @DisplayName("nimmt den ersten benannten Teil des Musters als Namensanfang")
    void shouldTakeTheFirstPartOfThePattern() {
        final Environment first = new Environment("eu-prod", List.of("eu", "prod"), "ns", null);

        assertThat(EnvironmentGroups.prefix(first)).isEqualTo("eu");
        assertThat(EnvironmentGroups.prefix(environment("prod", null))).isNull();
        assertThat(EnvironmentGroups.prefix(environment("prod-", null))).isNull();
    }

    @Test
    @DisplayName("gruppiert zuerst nach Cluster, Umgebungen ohne Cluster zuletzt")
    void shouldGroupByCluster() {
        final EnvironmentGroups groups = EnvironmentGroups.of(model(List.of(environment("dev-a", "east"),
            environment("dev-b", "west"), environment("test", "east"), environment("local", null))));

        assertThat(groups.rotated()).isFalse();
        assertThat(groups.basis()).isEqualTo(EnvironmentGroups.Basis.CLUSTER);
        assertThat(groups.groups()).extracting(EnvironmentGroups.Group::name, EnvironmentGroups.Group::environments)
            .containsExactly(tuple("east", List.of("dev-a", "test")), tuple("west", List.of("dev-b")),
                tuple(null, List.of("local")));
    }

    @Test
    @DisplayName("gruppiert nach dem Ordner der Definitionen, wenn Cluster und Namen nichts hergeben")
    void shouldGroupByFolder() {
        final List<Environment> environments = named("alpha", "beta", "gamma");
        final List<DeliveryDefinition> definitions = List.of(definition("alpha", "apps/eu/alpha.yaml"),
            definition("beta", "apps/eu/beta.yaml"), definition("gamma", "apps/us/gamma.yaml"));
        final List<Delivery> deliveries = List.of(delivery("alpha"), delivery("beta"), delivery("gamma"));

        final EnvironmentGroups groups = EnvironmentGroups.of(new DeploymentModel(definitions, environments,
            deliveries, null, null, null, null));

        assertThat(groups.basis()).isEqualTo(EnvironmentGroups.Basis.FOLDER);
        assertThat(groups.groups()).extracting(EnvironmentGroups.Group::name, EnvironmentGroups.Group::environments)
            .containsExactly(tuple("apps/eu", List.of("alpha", "beta")), tuple(null, List.of("gamma")));
    }

    @Test
    @DisplayName("bildet keine Gruppe ohne Cluster, Namensanfang und Ordner")
    void shouldNotGroupWithoutAnything() {
        final EnvironmentGroups groups = EnvironmentGroups.of(model(List.of(environment("test", "one"),
            environment("prod", "one"), environment("demo", "one"))));

        assertThat(groups.basis()).isEqualTo(EnvironmentGroups.Basis.NONE);
        assertThat(groups.grouped()).isFalse();
        assertThat(groups.groups()).singleElement().satisfies(group -> {
            assertThat(group.name()).isNull();
            assertThat(group.environments()).containsExactly("demo", "prod", "test");
        });
    }

    private static DeliveryDefinition definition(final String name, final String file) {
        return new DeliveryDefinition(name, DeliveryDefinition.Kind.SINGLE, null, null, null, null,
            new DeliveryDefinition.Origin("r", "main", file, 1), null);
    }

    private static Delivery delivery(final String environment) {
        return new Delivery(environment, new Delivery.ChartSource("r", null, "main", "abc", "charts/order", "order",
            "1.0", ""), null, "shop-" + environment, environment, null, List.of("order"),
            Delivery.Rendering.RENDERED, null, List.of());
    }
}
