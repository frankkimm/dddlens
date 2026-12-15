package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.model.view.DeploymentSamples;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Views of the operations: matrix, tree, resource and icons")
class DeploymentViewsTest {

    @Test
    @DisplayName("shows per application and environment the delivery and marks a difference to the one before")
    void shouldAssembleMatrix() {
        final DeploymentView.Overview view = (DeploymentView.Overview) DeploymentViews.assemble(
            DeploymentSamples.snapshot(), new DeploymentQuery.Overview());

        assertThat(view.environments()).extracting(DeploymentView.EnvironmentColumn::id)
            .containsExactly("prod", "test");
        assertThat(view.rows()).singleElement().satisfies(row -> {
            assertThat(row.application().id()).isEqualTo("order");
            assertThat(row.component()).isEqualTo("order");
            assertThat(row.cells()).extracting(DeploymentView.MatrixCell::environment, DeploymentView.MatrixCell::images,
                DeploymentView.MatrixCell::differs).containsExactly(
                    tuple("prod", List.of("example/order:1"), false),
                    tuple("test", List.of("example/order:2"), true));
        });
        assertThat(view.findings()).extracting(DeploymentView.FindingRow::category)
            .containsExactly("workload-without-limits", "property-without-value", "management-endpoint-exposed");
        assertThat(view.definitions()).singleElement().satisfies(definition -> assertThat(definition.source().web())
            .startsWith("https://github.com/example/shop/blob/main/apps/order.yaml"));
        assertThat(view.catalog()).extracting(DeploymentView.CatalogRow::kind, DeploymentView.CatalogRow::owner)
            .containsExactly(tuple("component", "team"), tuple("product_system", ""),
                tuple("business_area", ""));
        // the component names its product system; the business area is the one of its product system
        assertThat(view.catalog().getFirst()).satisfies(row -> {
            assertThat(row.links()).containsExactly(new DeploymentView.CatalogLink("Wiki",
                "https://wiki.example.com/order"));
            assertThat(row.area()).isEqualTo("sales");
            assertThat(row.systemLinks()).containsExactly(new DeploymentView.CatalogLink("Board",
                "https://wiki.example.com/shop"));
            assertThat(row.areaLinks()).containsExactly(new DeploymentView.CatalogLink("Handbook",
                "https://wiki.example.com/sales"));
        });
        // the process of the application with the cells of its application and the mark of differing versions
        assertThat(view.processes()).singleElement().satisfies(row -> {
            assertThat(row.process()).isEqualTo(new ElementRef(ElementRef.Kind.PROCESS, "order", "ordering",
                "Ordering"));
            assertThat(row.application().id()).isEqualTo("order");
            assertThat(row.cells()).extracting(DeploymentView.MatrixCell::environment, DeploymentView.MatrixCell::differs)
                .containsExactly(tuple("prod", false), tuple("test", true));
            assertThat(row.differs()).isTrue();
        });
    }

    @Test
    @DisplayName("shows the tree, a resource with its source and finding, and the icons")
    void shouldAssembleTreeResourceAndIcons() {
        final WorkspaceSnapshot snapshot = DeploymentSamples.snapshot();
        final DeploymentView.Tree tree = (DeploymentView.Tree) DeploymentViews.assemble(snapshot,
            new DeploymentQuery.Tree("test", "order"));
        final DeploymentView.ResourceDetail resource = (DeploymentView.ResourceDetail) DeploymentViews.assemble(
            snapshot, new DeploymentQuery.Resource("test", "order", "shop", "Deployment", "order"));
        final DeploymentView.Icons icons = (DeploymentView.Icons) DeploymentViews.assemble(snapshot,
            new DeploymentQuery.Icons());

        assertThat(tree.environments()).containsExactly("prod", "test");
        assertThat(tree.frames()).singleElement().satisfies(frame -> assertThat(frame.rows().getFirst().cards())
            .extracting(DeploymentView.TreeCard::id).containsExactly("shop/Deployment/order"));
        assertThat(resource.concept()).isEqualTo("workload");
        assertThat(resource.source().web()).isEqualTo(
            "https://github.com/example/shop/blob/0123456789abcdef/charts/order/templates/deployment.yaml#L4");
        assertThat(resource.findings()).extracting(DeploymentView.FindingRow::message).containsExactly("no limits");
        assertThat(icons.icons().get("Deployment").small()).isEqualTo("<svg>small</svg>");
    }

    @Test
    @DisplayName("compares what is delivered of an application in two environments")
    void shouldCompareTwoEnvironments() {
        final WorkspaceSnapshot snapshot = DeploymentSamples.snapshot();
        final DeploymentView.Comparison comparison = (DeploymentView.Comparison) DeploymentViews.assemble(snapshot,
            new DeploymentQuery.Comparison("order", "prod", "test"));

        assertThat(comparison.environments()).containsExactly("prod", "test");
        assertThat(comparison.rows()).extracting(DeploymentView.DifferenceRow::aspect,
            DeploymentView.DifferenceRow::before, DeploymentView.DifferenceRow::after)
            .contains(tuple("IMAGE", "example/order:1", "example/order:2"));
        assertThatThrownBy(() -> DeploymentViews.assemble(snapshot, new DeploymentQuery.Comparison("order",
            "prod", "dev"))).isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("rejects an unknown tree or resource")
    void shouldRejectUnknown() {
        final WorkspaceSnapshot snapshot = DeploymentSamples.snapshot();

        assertThatThrownBy(() -> DeploymentViews.assemble(snapshot, new DeploymentQuery.Tree("dev", "order")))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> DeploymentViews.assemble(snapshot, new DeploymentQuery.Resource("test", "order",
            "shop", "Service", "order"))).isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("shows the properties per environment, filling an environment without value, with the findings")
    void shouldAssembleProperties() {
        final DeploymentView.Properties view = (DeploymentView.Properties) DeploymentViews.assemble(
            DeploymentSamples.snapshot(), new DeploymentQuery.Properties("order"));

        assertThat(view.environments()).containsExactly("prod", "test");
        assertThat(view.rows()).singleElement().satisfies(row -> {
            assertThat(row.key()).isEqualTo("orders.queue");
            assertThat(row.channels()).containsExactly("orders");
            assertThat(row.values()).extracting(DeploymentView.PropertyCell::environment,
                DeploymentView.PropertyCell::source, DeploymentView.PropertyCell::value).containsExactly(
                    tuple("prod", "NONE", null), tuple("test", "CONFIGURATION", "orders-test"));
            assertThat(row.values().get(1).holder()).isEqualTo("ConfigMap/order queue");
            assertThat(row.values().get(1).origins()).singleElement().satisfies(origin -> assertThat(origin.web())
                .isEqualTo("https://github.com/example/shop/blob/main/env/test/values.yaml#L2"));
        });
        assertThat(view.findings()).extracting(DeploymentView.FindingRow::message)
            .containsExactly("no value in prod");
        assertThat(((DeploymentView.Properties) DeploymentViews.assemble(DeploymentSamples.snapshot(),
            new DeploymentQuery.Properties("other"))).rows()).isEmpty();
    }

    @Test
    @DisplayName("shows the paths from outside of one application or of all, with their findings")
    void shouldAssembleReachability() {
        final DeploymentView.Reachability view = (DeploymentView.Reachability) DeploymentViews.assemble(
            DeploymentSamples.snapshot(), new DeploymentQuery.Reachability("order"));
        final DeploymentView.Reachability all = (DeploymentView.Reachability) DeploymentViews.assemble(
            DeploymentSamples.snapshot(), new DeploymentQuery.Reachability(null));

        assertThat(view.application().id()).isEqualTo("order");
        assertThat(view.rows()).singleElement().satisfies(row -> {
            assertThat(row.environment()).isEqualTo("test");
            assertThat(row.access()).isEqualTo("Ingress/shop");
            assertThat(row.hosts()).containsExactly("shop.example.com");
            assertThat(row.operations()).containsExactly("GET /orders", "GET /api/orders/{orderId}");
            assertThat(row.management()).isTrue();
        });
        assertThat(view.findings()).extracting(DeploymentView.FindingRow::category)
            .containsExactly("management-endpoint-exposed");
        assertThat(all.application()).isNull();
        assertThat(all.rows()).hasSize(1);
        assertThat(((DeploymentView.Reachability) DeploymentViews.assemble(DeploymentSamples.snapshot(),
            new DeploymentQuery.Reachability("other"))).rows()).isEmpty();
    }
}
