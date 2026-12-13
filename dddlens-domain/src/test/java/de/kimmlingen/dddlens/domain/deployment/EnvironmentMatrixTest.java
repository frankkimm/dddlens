package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EnvironmentMatrixTest {

    private static Delivery delivery(final String environment, final String application, final String version,
            final String tag) {
        final Resource workload = new Resource("Deployment", "apps", application, "shop-" + environment, null, null,
            null, new ResourceConcept.Workload(new ImageRef(null, "example/" + application, tag, null), 1, null,
                null, null, null, null, Map.of("app", application), false), application);
        return new Delivery(application + "-" + environment, new Delivery.ChartSource("r", null, "main", "abc",
            "charts/" + application, application, version, ""), null, "shop-" + environment, environment, null,
            List.of(application), Delivery.Rendering.RENDERED, null, List.of(workload));
    }

    private static CatalogEntry component(final String name, final String system) {
        return new CatalogEntry(CatalogEntry.Kind.COMPONENT, name, null, null, null, system, null, null, null, null,
            null, null, null, null, "catalog-info.yaml");
    }

    @Test
    @DisplayName("groups the applications by product system and marks the cells that differ")
    void shouldGroupAndMarkDifferences() {
        final DeploymentModel model = new DeploymentModel(null, List.of(new Environment("test", List.of("test"),
            "shop-test", null), new Environment("prod", List.of("prod"), "shop-prod", null)), List.of(delivery("test",
            "order", "1.1", "2"), delivery("prod", "order", "1.0", "1"), delivery("test", "shipping", "2.0", "5"),
            delivery("test", "archive", "0.1", "1"), delivery("prod", "archive", "0.1", "1")), null, null, null,
            null);
        final Catalog catalog = new Catalog(List.of(component("order", "shop"), component("archive", "back-office")),
            Map.of("order", "order", "archive", "archive"));

        final EnvironmentMatrix matrix = EnvironmentMatrix.of(model, catalog);

        assertThat(matrix.rows()).extracting(EnvironmentMatrix.Row::application).containsExactly("archive",
            "order", "shipping");
        assertThat(matrix.systems()).containsExactly("back-office", "shop", null);
        final List<String> environments = matrix.environments().stream().map(Environment::id).toList();
        final EnvironmentMatrix.Row order = matrix.rows().get(1);
        assertThat(order.component()).isEqualTo("order");
        final EnvironmentMatrix.Cell later = order.cells().get(environments.indexOf("prod") > environments.indexOf(
            "test") ? environments.indexOf("prod") : environments.indexOf("test"));
        assertThat(later.differs()).isTrue();
        assertThat(matrix.rows().getFirst().cells()).noneMatch(cell -> cell != null && cell.differs());
        assertThat(matrix.rows().get(2).cells()).containsNull();
        assertThat(order.cells()).allSatisfy(cell -> assertThat(cell.images()).singleElement().asString()
            .startsWith("example/order"));
    }
}
