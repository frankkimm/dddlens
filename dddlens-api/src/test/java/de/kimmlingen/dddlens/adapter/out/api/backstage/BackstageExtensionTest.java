package de.kimmlingen.dddlens.adapter.out.api.backstage;

import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.catalog.CatalogFact;
import de.kimmlingen.dddlens.spi.catalog.CatalogFile;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Reading the catalogue of Backstage")
class BackstageExtensionTest {

    private static final String CATALOG = """
        # catalogue of the shop
        apiVersion: backstage.io/v1alpha1
        kind: Component
        metadata:
          name: order
          title: Orders
          description: Takes orders
          annotations:
            jfrog-artifactory/image-name: example/order, example/order-worker
            backstage.io/kubernetes-label-selector: app=order
            argocd/app-selector: team=orders
          links:
            - url: https://docs.example.com/order
              title: Handbook
            - url: https://wiki.example.com/order
        spec:
          type: service
          lifecycle: production
          owner: group:default/team-orders
          system: system:shop
          providesApis: [orders-api]
          consumesApis: ["api:default/payments-api"]
        ---
        apiVersion: backstage.io/v1alpha1
        kind: System
        metadata:
          name: shop
        spec:
          owner: team-sales
          domain: sales
        ---
        apiVersion: backstage.io/v1alpha1
        kind: Location
        metadata:
          name: more
        spec:
          target: ./a.yaml
          targets: [./b.yaml]
        ---
        apiVersion: backstage.io/v1alpha1
        kind: Group
        metadata:
          name: team-orders
        ---
        apiVersion: v1
        kind: ConfigMap
        metadata:
          name: not-backstage
        ---
        kind: [broken
        ---
        apiVersion: backstage.io/v1alpha1
        kind: API
        metadata:
          name: orders-api
        spec:
          type: openapi
        """;

    @Test
    @DisplayName("reads components, systems, interfaces and locations with their lines and skips the rest")
    void shouldReadTheEntries() {
        final List<CatalogFact> facts = new BackstageExtension().entries(new CatalogFile("catalog-info.yaml",
            CATALOG));

        assertThat(facts).extracting(CatalogFact::kind).containsExactly(CatalogEntry.Kind.COMPONENT,
            CatalogEntry.Kind.PRODUCT_SYSTEM, CatalogEntry.Kind.LOCATION, CatalogEntry.Kind.API);
        assertThat(facts).extracting(CatalogFact::line).containsExactly(2, 24, 32, 52);
        final CatalogFact order = facts.getFirst();
        assertThat(order.name()).isEqualTo("order");
        assertThat(order.title()).isEqualTo("Orders");
        assertThat(order.description()).isEqualTo("Takes orders");
        assertThat(order.owner()).isEqualTo("team-orders");
        assertThat(order.system()).isEqualTo("shop");
        assertThat(order.type()).isEqualTo("service");
        assertThat(order.lifecycle()).isEqualTo("production");
        assertThat(order.links()).containsEntry("Handbook", "https://docs.example.com/order")
            .containsEntry("https://wiki.example.com/order", "https://wiki.example.com/order");
        assertThat(order.assignment().images()).containsExactly("example/order", "example/order-worker");
        assertThat(order.assignment().resourceSelector()).isEqualTo("app=order");
        assertThat(order.assignment().deliverySelector()).isEqualTo("team=orders");
        assertThat(order.provides()).containsExactly("orders-api");
        assertThat(order.consumes()).containsExactly("payments-api");
        assertThat(facts.get(1).area()).isEqualTo("sales");
        assertThat(facts.get(2).targets()).containsExactly("./a.yaml", "./b.yaml");
        assertThat(new BackstageExtension().describe().kind()).isEqualTo(ExtensionKind.CATALOG);
        assertThat(facts.get(3).definition()).isNull();
        assertThat(order.definition()).isNull();
    }

    @Test
    @DisplayName("reads the definition of an interface as location, as text or as nested document")
    void shouldReadDefinitions() {
        final List<CatalogFact> facts = new BackstageExtension().entries(new CatalogFile("catalog-info.yaml", """
            apiVersion: backstage.io/v1alpha1
            kind: API
            metadata:
              name: by-file
            spec:
              type: openapi
              definition:
                $text: ./specs/orders.yaml
            ---
            apiVersion: backstage.io/v1alpha1
            kind: API
            metadata:
              name: by-address
            spec:
              type: openapi
              definition:
                $openapi: https://example.org/payments.yaml
            ---
            apiVersion: backstage.io/v1alpha1
            kind: API
            metadata:
              name: as-text
            spec:
              type: openapi
              definition: |
                openapi: 3.0.0
                paths: {}
            ---
            apiVersion: backstage.io/v1alpha1
            kind: API
            metadata:
              name: nested
            spec:
              type: openapi
              definition:
                openapi: 3.0.0
                paths: {}
            ---
            apiVersion: backstage.io/v1alpha1
            kind: API
            metadata:
              name: empty
            spec:
              type: openapi
              definition: {}
            """));

        assertThat(facts).extracting(CatalogFact::definition).containsExactly(
            new CatalogEntry.Definition(false, "./specs/orders.yaml"),
            new CatalogEntry.Definition(false, "https://example.org/payments.yaml"),
            new CatalogEntry.Definition(true, "openapi: 3.0.0\npaths: {}"), facts.get(3).definition(), null);
        assertThat(facts.get(1).definition().address()).isTrue();
        assertThat(facts.get(0).definition().address()).isFalse();
        assertThat(facts.get(3).definition().inline()).isTrue();
        assertThat(facts.get(3).definition().value()).contains("openapi").contains("3.0.0");
        assertThat(facts.get(3).entry("catalog-info.yaml").definition()).isEqualTo(facts.get(3).definition());
    }
}
