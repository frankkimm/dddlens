package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class CatalogCheckTest {

    private static final TypeRef ORDERS_API = TypeRef.of("com.example.order.api.OrdersApi");
    private static final TypeRef PAYMENT_API = TypeRef.of("com.example.payment.api.PaymentApi");
    private static final TypeRef PAYMENT_CLIENT = TypeRef.of("com.example.order.adapter.out.PaymentRestClient");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.Adapter");

    private static SystemModel system(final List<String> provides, final List<String> consumes) {
        final SystemModel model = new SystemModel(List.of(
            new SystemParticipant.ApplicationParticipant("order", null, List.of(new OfferedInterface("order",
                ORDERS_API, ADAPTER, List.of())), List.of(new UsedInterface("order", PAYMENT_CLIENT, ADAPTER,
                    List.of(), List.of()))),
            new SystemParticipant.ApplicationParticipant("payment", null, List.of(new OfferedInterface("payment",
                PAYMENT_API, ADAPTER, List.of())), List.of())),
            List.of(new InterfaceRelation(new End("order", PAYMENT_CLIENT), new End("payment", PAYMENT_API),
                new InterfaceRelation.Declared(null))), List.of(), List.of());
        final CatalogEntry order = new CatalogEntry(CatalogEntry.Kind.COMPONENT, "order", null, null, null, null,
            null, null, null, null, null, provides, consumes, null, "catalog-info.yaml");
        return model.withDeployment(DeploymentModel.NONE, new Catalog(List.of(order), Map.of("order", "order")),
            List.of());
    }

    @Test
    @DisplayName("matches the names of the catalogue with the interfaces of the code")
    void shouldMatchTheNames() {
        assertThat(CatalogCheck.check(system(List.of("orders-api"), List.of("payments-api")))).isEmpty();
        assertThat(CatalogCheck.key("PaymentRestClient")).isEqualTo("payment");
        assertThat(CatalogCheck.key("payments-api")).isEqualTo("payment");
    }

    @Test
    @DisplayName("finds interfaces of the catalogue the code lacks and of the code the catalogue lacks")
    void shouldFindTheDifferences() {
        final List<SystemFinding> findings = CatalogCheck.check(system(List.of("orders-api", "returns-api"),
            List.of()));

        assertThat(findings).extracting(SystemFinding::category).containsExactly(
            SystemFinding.Category.CATALOG_API_NOT_IN_CODE);
        assertThat(findings.getFirst().subject()).isEqualTo("returns-api");
        assertThat(CatalogCheck.check(system(List.of("returns-api"), List.of()))).extracting(
            SystemFinding::category).containsExactly(SystemFinding.Category.CATALOG_API_NOT_IN_CODE,
                SystemFinding.Category.CODE_API_NOT_IN_CATALOG);
        assertThat(CatalogCheck.check(system(List.of(), List.of()))).isEmpty();
    }

    @Test
    @DisplayName("does not take a description named under consumesApis for an interface the application offers")
    void shouldNotTakeAConsumedSpecificationAsOffered() {
        final ApiSpecification own = new ApiSpecification("Returns API", "returns.yaml", List.of());
        final ApiSpecification used = new ApiSpecification("Invoices API", "invoices.yaml", List.of());
        final SystemModel plain = system(List.of("orders-api", "returns-api"), List.of("payments-api"));
        final SystemModel model = new SystemModel(plain.participants(), plain.interfaceRelations(), List.of(),
            List.of(), List.of(), List.of(), List.of(), new SystemContracts(Map.of("order", List.of(own, used)),
                Map.of("order", List.of(used)), null, null)).withDeployment(DeploymentModel.NONE, plain.catalog(),
                    List.of());

        assertThat(CatalogCheck.check(model)).isEmpty();
        assertThat(model.contracts().provided("order")).containsExactly(own);
        assertThat(model.contracts().provided("payment")).isEmpty();
    }

    @Test
    @DisplayName("finds images of the catalogue no delivered workload runs")
    void shouldFindImagesWithoutWorkload() {
        final Resource workload = new Resource("Deployment", "apps", "order", "shop", null, null, null,
            new ResourceConcept.Workload(new ImageRef("registry.example", "example/order", "1", null), 1, null,
                null, null, null, null, Map.of(), false), "order");
        final Delivery delivery = new Delivery("order-test", new Delivery.ChartSource("r", null, "main", null,
            "charts/order", "order", "1.0", ""), null, "shop", "test", null, List.of("order"),
            Delivery.Rendering.RENDERED, null, List.of(workload));
        final CatalogEntry order = new CatalogEntry(CatalogEntry.Kind.COMPONENT, "order", null, null, null, null,
            null, null, null, null, new CatalogEntry.Assignment(List.of("order", "order-archive"), null, null,
                null), List.of(), List.of(), null, "catalog-info.yaml");
        final SystemModel model = system(List.of(), List.of()).withDeployment(DeploymentModel.NONE.withDeliveries(
            List.of(delivery)), new Catalog(List.of(order), Map.of("order", "order")), List.of());

        assertThat(CatalogCheck.check(model)).extracting(SystemFinding::category, SystemFinding::subject)
            .containsExactly(tuple(SystemFinding.Category.CATALOG_IMAGE_WITHOUT_WORKLOAD, "order-archive"));
    }
}
