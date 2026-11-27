package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.LayerRule;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlacementServiceLayerTest {

    private static final String BASE = "com.example.shop";

    private final PlacementService defaults = new PlacementService(BASE, List.of(), Map.of());

    @ParameterizedTest(name = "{0} lies in {1}")
    @CsvSource({
        "domain.Order, d",
        "domain.model.OrderLine, d",
        "application.usecase.PlaceOrderHandler, app",
        "application.model.OrderSummary, app",
        "application.port.in.PlaceOrderUseCase, in",
        "application.port.out.OrderRepository, out",
        "adapter.in.rest.OrdersController, a.in",
        "adapter.out.persistence.OrderEntity, a.out",
        "api.rest.OrdersApi, api",
        "client.payment.model.Amount, client"
    })
    void shouldDeriveTheLayerFromThePackage(final String type, final String abbreviation) {
        assertThat(defaults.layer(TypeRef.of(BASE + "." + type)).abbreviation()).isEqualTo(abbreviation);
    }

    @Test
    void shouldNameKnownLayersAndTakeTheFirstSegmentOtherwise() {
        assertThat(defaults.layer(TypeRef.of(BASE + ".application.port.in.X"))).isEqualTo(Layer.INBOUND_PORT);
        assertThat(defaults.layer(TypeRef.of(BASE + ".shared.money.Money"))).isEqualTo(new Layer("shared", "shared"));
    }

    @Test
    void shouldGiveNoLayerToTypesInOrOutsideTheBasePackage() {
        assertThat(defaults.layer(TypeRef.of(BASE + ".ShopApplication"))).isNull();
        assertThat(defaults.layer(TypeRef.of("java.lang.String"))).isNull();
        assertThat(defaults.layer(TypeRef.of("com.example.shopping.domain.Cart"))).isNull();
        assertThat(new PlacementService("", List.of(), Map.of()).layer(TypeRef.of("domain.Order"))).isNull();
    }

    @Test
    void shouldPreferConfiguredLayersAndTheMostSpecificRule() {
        final Layer kernel = new Layer("Shared kernel", "sk");
        final Layer events = new Layer("Domain events", "ev");
        final PlacementService service = new PlacementService(BASE, List.of(
            rule("domain..", kernel), rule("domain.event..", events)), Map.of());

        assertThat(service.layer(TypeRef.of(BASE + ".domain.Order"))).isEqualTo(kernel);
        assertThat(service.layer(TypeRef.of(BASE + ".domain.event.OrderPlaced"))).isEqualTo(events);
        assertThat(service.layer(TypeRef.of(BASE + ".application.port.in.X"))).isEqualTo(Layer.INBOUND_PORT);
    }

    @Test
    void shouldRejectConfiguredRulesOfTheSameSpecificityWithDifferentLayers() {
        final PlacementService service = new PlacementService(BASE, List.of(
            rule("domain..", new Layer("A", "a")), rule("..domain..", new Layer("B", "b"))), Map.of());
        final PlacementService same = new PlacementService(BASE, List.of(
            rule("domain..", Layer.DOMAIN), rule("domain..", Layer.DOMAIN)), Map.of());

        assertThat(new LayerRule(PackagePattern.relativeTo(BASE, "domain.."), Layer.DOMAIN).specificity())
            .isEqualTo(new LayerRule(new PackagePattern("..x.y.z.domain"), Layer.DOMAIN).specificity());
        assertThat(same.layer(TypeRef.of(BASE + ".domain.Order"))).isEqualTo(Layer.DOMAIN);
        final PlacementService conflicting = new PlacementService(BASE, List.of(
            rule("domain..", new Layer("A", "a")), rule("domain..", new Layer("B", "b"))), Map.of());
        assertThatThrownBy(() -> conflicting.layer(TypeRef.of(BASE + ".domain.Order")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("layer rules of the same specificity assign different layers: A, B");
        assertThat(service.layer(TypeRef.of(BASE + ".domain.Order")).name()).isEqualTo("A");
    }

    @Test
    void shouldSortLayersInTheOrderOfTheArchitecture() {
        final List<Layer> sorted = List.of(new Layer("shared", "shared"), Layer.OUTBOUND_ADAPTER, new Layer("api",
            "api"), Layer.DOMAIN, Layer.INBOUND_PORT).stream().sorted(Layer.ARCHITECTURE_ORDER).toList();

        assertThat(sorted).containsExactly(Layer.DOMAIN, Layer.INBOUND_PORT, Layer.OUTBOUND_ADAPTER,
            new Layer("api", "api"), new Layer("shared", "shared"));
        assertThat(Layer.DOMAIN.isDefault()).isTrue();
        assertThat(new Layer("api", "api").isDefault()).isFalse();
        assertThatThrownBy(() -> new Layer(" ", "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldWriteTheAbbreviationOfThePlacement() {
        final TypePlacement both = new TypePlacement(Layer.INBOUND_PORT,
            new de.kimmlingen.dddlens.domain.model.ModuleRef("shop-application", "app"));

        assertThat(both.abbreviation(true, true)).isEqualTo("in:app");
        assertThat(both.abbreviation(true, false)).isEqualTo("in");
        assertThat(both.abbreviation(false, true)).isEqualTo("app");
        assertThat(both.abbreviation(false, false)).isEmpty();
        assertThat(new TypePlacement(null, null).isEmpty()).isTrue();
        assertThat(new TypePlacement(Layer.DOMAIN, null).abbreviation(true, true)).isEqualTo("d");
    }

    private static LayerRule rule(final String pattern, final Layer layer) {
        return new LayerRule(PackagePattern.relativeTo(BASE, pattern), layer);
    }
}
