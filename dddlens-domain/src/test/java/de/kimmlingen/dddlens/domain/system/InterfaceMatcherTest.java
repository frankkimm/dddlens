package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("InterfaceMatcher")
class InterfaceMatcherTest {

    private static final TypeRef CLIENT = TypeRef.of("com.example.Client");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.Adapter");

    @Test
    @DisplayName("matches operations by method and path regardless of parameter names")
    void shouldMatchByMethodAndPath() {
        final UsedInterface client = client(op("find", "GET", "/orders", "/{orderId}"),
            op("create", "POST", "/orders", ""));
        final OfferedInterface orders = offered("order", "OrdersApi", op("get", "GET", "/orders/", "{id}"),
            op("place", "POST", "/orders", ""));

        final InterfaceMatcher.Result result = InterfaceMatcher.match(client, List.of(orders), name -> null);

        assertThat(result.applications()).containsExactly("order");
        assertThat(result.hits().get("order").get(orders))
            .extracting(InterfaceRelation.OperationMatch::offeredOperation)
            .containsExactly("get", "place");
        assertThat(result.unmatchedFor("order")).isEmpty();
    }

    @Test
    @DisplayName("reports the client operations that hit no operation of an application")
    void shouldReportUnmatchedOperations() {
        final UsedInterface client = client(op("find", "GET", "/orders", "/{id}"), op("cancel", "DELETE", "/orders",
            "/{id}"), new Operation("plain", "void", List.of()));
        final OfferedInterface orders = offered("order", "OrdersApi", op("get", "GET", "/orders", "/{id}"));

        final InterfaceMatcher.Result result = InterfaceMatcher.match(client, List.of(orders), name -> null);

        assertThat(result.unmatchedFor("order")).containsExactly("cancel DELETE /orders/{id}");
        assertThat(result.withEndpoint()).hasSize(2);
    }

    @Test
    @DisplayName("finds hits in several interfaces and applications")
    void shouldGroupHitsByApplicationAndInterface() {
        final UsedInterface client = client(op("find", "GET", "/orders", "/{id}"), op("lines", "GET", "/lines", ""));
        final OfferedInterface orders = offered("order", "OrdersApi", op("get", "GET", "/orders", "/{id}"));
        final OfferedInterface lines = offered("order", "LinesApi", op("all", "GET", "/lines", ""));
        final OfferedInterface copy = offered("archive", "ArchiveApi", op("get", "GET", "/orders", "/{id}"));

        final InterfaceMatcher.Result result = InterfaceMatcher.match(client, List.of(orders, lines, copy),
            name -> null);

        assertThat(result.applications()).containsExactly("archive", "order");
        assertThat(result.hits().get("order")).containsOnlyKeys(lines, orders);
    }

    @Test
    @DisplayName("puts the prefix of the offering application in front of its paths")
    void shouldApplyPrefix() {
        final UsedInterface client = client(op("find", "GET", "/api/orders", "/{id}"));
        final OfferedInterface orders = offered("order", "OrdersApi", op("get", "GET", "/orders", "/{id}"));

        assertThat(InterfaceMatcher.match(client, List.of(orders), name -> null).applications()).isEmpty();
        assertThat(InterfaceMatcher.match(client, List.of(orders), name -> "/api").applications())
            .containsExactly("order");
    }

    private static UsedInterface client(final Operation... operations) {
        return new UsedInterface("shop", CLIENT, ADAPTER, List.of(operations), List.of());
    }

    private static OfferedInterface offered(final String application, final String name,
            final Operation... operations) {
        return new OfferedInterface(application, TypeRef.of("com.example." + name), ADAPTER, List.of(operations));
    }
}
