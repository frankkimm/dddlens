package de.kimmlingen.dddlens.domain.catalog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Software catalogue")
class CatalogTest {

    private static CatalogEntry entry(final CatalogEntry.Kind kind, final String name) {
        return new CatalogEntry(kind, name, null, null, null, null, null, null, null, null, null, null, null, null,
            null);
    }

    @Test
    @DisplayName("sorts entries by kind and name and finds the component of an application")
    void shouldFindComponent() {
        final CatalogEntry order = entry(CatalogEntry.Kind.COMPONENT, "order");
        final CatalogEntry api = entry(CatalogEntry.Kind.API, "orders");
        final CatalogEntry area = entry(CatalogEntry.Kind.BUSINESS_AREA, "sales");
        final Catalog catalog = new Catalog(List.of(api, area, order), Map.of("order-app", "order"));

        assertThat(catalog.entries()).containsExactly(order, area, api);
        assertThat(catalog.component("order-app")).contains(order);
        assertThat(catalog.component("other")).isEmpty();
        assertThat(catalog.entry(CatalogEntry.Kind.API, "orders")).contains(api);
        assertThat(catalog.isEmpty()).isFalse();
        assertThat(Catalog.NONE.isEmpty()).isTrue();
    }

    @Test
    @DisplayName("shows the title if there is one and needs a name")
    void shouldShowTitle() {
        final CatalogEntry titled = new CatalogEntry(CatalogEntry.Kind.COMPONENT, "order", "Orders", null, "team-a",
            "shop", null, "service", "production", Map.of("Docs", "https://docs.example.com"),
            new CatalogEntry.Assignment(List.of("order"), "app=order", null, null), List.of("orders"), null, null,
            "catalog-info.yaml");

        assertThat(titled.shown()).isEqualTo("Orders");
        assertThat(entry(CatalogEntry.Kind.COMPONENT, "order").shown()).isEqualTo("order");
        assertThat(titled.assignment().resourceSelector()).isEqualTo("app=order");
        assertThat(CatalogEntry.Assignment.NONE.images()).isEmpty();
        assertThatThrownBy(() -> entry(CatalogEntry.Kind.API, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(titled.place()).isEqualTo("catalog-info.yaml");
        assertThat(new CatalogEntry(CatalogEntry.Kind.API, "orders", null, null, null, null, null, null, null, null,
            null, null, null, null, "catalog-info.yaml", 12).place()).isEqualTo("catalog-info.yaml:12");
    }

    @Test
    @DisplayName("names a product system by its title, else by its name, and keeps the links in the order of the file")
    void shouldNameTheProductSystemByTitleAndKeepTheOrderOfLinks() {
        final LinkedHashMap<String, String> links = new LinkedHashMap<>();
        links.put("Wiki", "https://wiki.example.com");
        links.put("Board", "https://board.example.com");
        final CatalogEntry shop = new CatalogEntry(CatalogEntry.Kind.PRODUCT_SYSTEM, "shop", "Online shop", null, null,
            null, null, null, null, links, null, null, null, null, null);
        final Catalog catalog = new Catalog(List.of(shop, entry(CatalogEntry.Kind.PRODUCT_SYSTEM, "billing")),
            Map.of());

        assertThat(catalog.systemTitle("shop")).isEqualTo("Online shop");
        assertThat(catalog.systemTitle("billing")).isEqualTo("billing");
        assertThat(catalog.systemTitle("unknown")).isEqualTo("unknown");
        assertThat(catalog.systemTitle("")).isEmpty();
        assertThat(shop.links().keySet()).containsExactly("Wiki", "Board");
    }
}
