package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.application.model.view.DeploymentSamples;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Search for the elements of the operations")
class DeploymentSearchTest {

    private final WorkspaceIndex index = WorkspaceIndex.of(DeploymentSamples.snapshot());

    @Test
    @DisplayName("finds environments, definitions, charts and resources with their application")
    void shouldFindDeliveries() {
        assertThat(index.search("prod", 50)).extracting(ElementRef::kind, ElementRef::application, ElementRef::id)
            .contains(tuple(ElementRef.Kind.ENVIRONMENT, null, "prod"),
                tuple(ElementRef.Kind.CHART, "order", "prod"),
                tuple(ElementRef.Kind.RESOURCE, "order", "prod/shop/Deployment/order"));
        assertThat(index.search("order-test", 50)).extracting(ElementRef::kind)
            .contains(ElementRef.Kind.DELIVERY);
    }

    @Test
    @DisplayName("findet einen Prozess auch in den Umgebungen, in denen seine Anwendung ausgeliefert ist")
    void shouldFindTheProcessInTheEnvironments() {
        assertThat(index.search("Ordering", 50)).extracting(ElementRef::kind, ElementRef::application, ElementRef::id,
            ElementRef::label).contains(tuple(ElementRef.Kind.PROCESS_DELIVERY, "order", "prod", "Ordering · prod"),
                tuple(ElementRef.Kind.PROCESS_DELIVERY, "order", "test", "Ordering · test"));
    }

    @Test
    @DisplayName("finds the catalogue entry of an application")
    void shouldFindCatalogue() {
        final List<ElementRef> hits = index.search("order", 200);

        assertThat(hits).extracting(ElementRef::kind, ElementRef::application, ElementRef::id)
            .contains(tuple(ElementRef.Kind.CATALOG_ENTRY, "order", "order"));
        assertThat(index.searchGroups("prod", 5)).extracting(View.SearchGroup::kind)
            .containsExactly(ElementRef.Kind.ENVIRONMENT, ElementRef.Kind.PROCESS_DELIVERY, ElementRef.Kind.CHART,
                ElementRef.Kind.RESOURCE);
    }

    @Test
    @DisplayName("nennt bei einer Ressource ihre Kubernetes-Art neben dem Namen")
    void shouldNameTheKindOfAResource() {
        assertThat(index.searchGroups("prod", 50)).filteredOn(group -> group.kind() == ElementRef.Kind.RESOURCE)
            .flatExtracting(View.SearchGroup::hits).extracting(View.SearchHit::role).contains("Deployment")
            .doesNotContainNull();
    }

    @Test
    @DisplayName("benennt ein Chart ohne Namen nach seinem Ordner, sonst nach dem Repository")
    void shouldNameAChartWithoutName() {
        assertThat(DeploymentSearch.chartName(chart("order", "1.2.0", "charts/order"))).isEqualTo("order 1.2.0");
        assertThat(DeploymentSearch.chartName(chart("", "", "envs/dev1-demo/"))).isEqualTo("envs/dev1-demo");
        assertThat(DeploymentSearch.chartName(chart("", "", "."))).isEqualTo("https://git.example.com/deploy");
        assertThat(DeploymentSearch.chartName(chart("", "", null))).isEqualTo("https://git.example.com/deploy");
    }

    private static Delivery.ChartSource chart(final String name, final String version, final String path) {
        return new Delivery.ChartSource("https://git.example.com/deploy", null, "main", "", path, name, version, "");
    }
}
