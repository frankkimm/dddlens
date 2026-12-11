package de.kimmlingen.dddlens.adapter.out.typescript;

import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import de.kimmlingen.dddlens.domain.workspace.HttpWrapper;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the example web shop, which shows the patterns of Angular, NgRx and generated clients the reader knows.
 */
@DisplayName("TypeScript on the example web shop")
class ShopWebTest {

    private static final Path SHOP = Path.of("../dddlens-examples/shop-web").toAbsolutePath().normalize();

    private static FrontendApplication shop;

    @BeforeAll
    static void read() {
        shop = new TypeScriptLanguageExtension().read("shop-web", SHOP, List.of(new HttpWrapper("Gateway", "send",
            "DELETE", 1))).orElseThrow();
    }

    @Test
    @DisplayName("reads the routes, loaded on demand as component and as children")
    void shouldReadRoutes() {
        assertThat(shop.allRoutes()).extracting(Route::path, Route::component, Route::lazy).contains(
            org.assertj.core.groups.Tuple.tuple("orders", "OrdersPage", false),
            org.assertj.core.groups.Tuple.tuple("orders/:id", "OrderDetailPage", true),
            org.assertj.core.groups.Tuple.tuple("checkout", "CheckoutPage", false));
        assertThat(shop.shell()).containsExactly("AppComponent");
    }

    @Test
    @DisplayName("resolves addresses from the environment, fields and helpers, and through the named wrapper")
    void shouldResolveAddresses() {
        assertThat(shop.calls()).filteredOn(call -> !call.generated()).extracting(call -> call.owner() + "."
            + call.member() + " " + call.verb() + " " + (call.path() == null ? call.operation() : call.path()))
            .containsExactlyInAnyOrder(
                "OrdersService.order GET /api/orders-service/orders/{…}",
                "OrdersService.cancel DELETE /api/orders-service/orders/{…}",
                "placeOrder$.placeOrder$ * placeOrder",
                "PaymentsStore.pay POST /api/payment-service/payments");
        assertThat(shop.calls()).filteredOn(ApiCall::generated).extracting(ApiCall::owner)
            .as("the requests of the generated client are no use of their own").containsOnly("OrdersApiClient");
    }

    @Test
    @DisplayName("reads actions, effects and the methods of a signal store")
    void shouldReadTheStore() {
        assertThat(shop.store()).extracting(StoreElement::kind, StoreElement::name).contains(
            org.assertj.core.groups.Tuple.tuple(StoreElement.Kind.ACTION, "[Orders] Load Order"),
            org.assertj.core.groups.Tuple.tuple(StoreElement.Kind.ACTION, "[Checkout] Place Order"),
            org.assertj.core.groups.Tuple.tuple(StoreElement.Kind.EFFECT, "OrdersEffects.loadOrder$"),
            org.assertj.core.groups.Tuple.tuple(StoreElement.Kind.EFFECT, "placeOrder$"),
            org.assertj.core.groups.Tuple.tuple(StoreElement.Kind.METHOD, "PaymentsStore.pay"));
        assertThat(shop.store()).filteredOn(element -> "OrdersEffects.loadOrder$".equals(element.name()))
            .singleElement().satisfies(effect -> {
                assertThat(effect.triggers()).containsExactly("[Orders] Load Order");
                assertThat(effect.calls()).contains("OrdersService.order");
            });
    }

    @Test
    @DisplayName("reaches the calls of a route through dispatched actions, effects and the signal store")
    void shouldReachThroughTheStore() {
        final FrontendReach reach = new FrontendReach();

        assertThat(reach.reach(shop, route("orders/:id")).calls()).extracting(ApiCall::member)
            .containsExactly("order");
        assertThat(reach.reach(shop, route("checkout")).calls()).filteredOn(call -> !call.generated())
            .extracting(ApiCall::member).containsExactlyInAnyOrder("placeOrder$", "pay");
        assertThat(reach.reach(shop, route("checkout")).calls()).filteredOn(ApiCall::generated)
            .as("the request the generated client makes for it").extracting(ApiCall::member)
            .containsExactly("placeOrder");
        assertThat(reach.unreachable(shop)).isEmpty();
    }

    @Test
    @DisplayName("names the design system whose code is missing and its component as external")
    void shouldNameTheMissingDesignSystem() {
        assertThat(shop.missingPackages()).containsExactly("@acme/design-system");
        assertThat(shop.components()).filteredOn(component -> "acme-button".equals(component.name()))
            .singleElement().satisfies(component -> assertThat(component.external()).isTrue());
    }

    private static Route route(final String path) {
        return shop.allRoutes().stream().filter(route -> path.equals(route.path()) && route.component() != null)
            .findFirst().orElseThrow();
    }
}
