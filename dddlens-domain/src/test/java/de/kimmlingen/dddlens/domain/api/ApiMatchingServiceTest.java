package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ApiMatchingService")
class ApiMatchingServiceTest {

    private static final SourceLocation AT = new SourceLocation("src/app/api.service.ts", 10);

    private final ApiMatchingService matching = new ApiMatchingService();

    @Test
    @DisplayName("matches a call through the prefix of its backend to the operation and the endpoint")
    void shouldMatchCallToOperationAndEndpoint() {
        final ApiCall call = call("ApiService", "orders", "GET", "api/core/orders/${id}");
        final FrontendApplication frontend = frontend(List.of(call), List.of(new FrontendComponent("OrderPage",
            "app-order", AT, false, null, List.of(), List.of("ApiService"), List.of("ApiService.orders"))));

        final ApiMatch match = matching.match(frontend, List.of(new PrefixMapping("/api/core", "core", "")),
            Map.of("core", List.of(spec(new ApiOperation("core", "findOrder", "GET", "/orders/{orderId}")))),
            Map.of("core", List.of(new ApiEndpoint("core", "GET", "/orders/{id}", "OrderController",
                "findOrder"))));

        assertThat(match.calls()).singleElement().satisfies(target -> {
            assertThat(target.application()).isEqualTo("core");
            assertThat(target.operation().operationId()).isEqualTo("findOrder");
            assertThat(target.endpoint().adapter()).isEqualTo("OrderController");
        });
        assertThat(match.findings()).isEmpty();
    }

    @Test
    @DisplayName("names unused operations, calls without operation, unresolved, unreachable and ambiguous calls")
    void shouldReportFindings() {
        final ApiCall unknown = call("ApiService", "unknown", "POST", "api/core/nothing");
        final ApiCall open = new ApiCall("ApiService", "open", "GET", null, "the path comes from a parameter", null,
            AT, false);
        final ApiCall unreachable = call("ApiService", "hidden", "GET", "api/core/orders");
        final ApiCall twice = call("ApiService", "twice", "DELETE", "api/core/orders/{…}");
        final FrontendApplication frontend = frontend(List.of(unknown, open, unreachable, twice), List.of(
            new FrontendComponent("OrderPage", "app-order", AT, false, null, List.of(), List.of("ApiService"),
                List.of("ApiService.unknown", "ApiService.open", "ApiService.twice"))));

        final ApiMatch match = matching.match(frontend, List.of(new PrefixMapping("/api/core", "core", "")),
            Map.of("core", List.of(spec(new ApiOperation("core", "listOrders", "GET", "/orders"),
                new ApiOperation("core", "unused", "GET", "/customers"),
                new ApiOperation("core", "deleteOrder", "DELETE", "/orders/{id}"),
                new ApiOperation("core", "deleteOrderToo", "DELETE", "/orders/{orderId}")))),
            Map.of());

        assertThat(match.findings()).extracting(ApiFinding::kind).contains(ApiFinding.Kind.NO_ENDPOINT,
            ApiFinding.Kind.UNRESOLVED_CALL, ApiFinding.Kind.UNREACHABLE_CALL, ApiFinding.Kind.AMBIGUOUS,
            ApiFinding.Kind.UNUSED_OPERATION);
        assertThat(match.findings()).filteredOn(finding -> finding.kind() == ApiFinding.Kind.UNUSED_OPERATION)
            .extracting(ApiFinding::element).containsExactlyInAnyOrder("unused", "deleteOrder", "deleteOrderToo");
    }

    @Test
    @DisplayName("matches a call of a generated client by the identifier of the operation, and keeps the path")
    void shouldMatchGeneratedClientByOperationId() {
        final ApiCall call = new ApiCall("OrderPage", "load", "GET", null, null, "listOrders", AT, false);
        final FrontendApplication frontend = frontend(List.of(call), List.of(new FrontendComponent("OrderPage",
            "app-order", AT, false, null, List.of(), List.of(), List.of())));

        final ApiMatch match = matching.match(frontend, List.of(), Map.of("core", List.of(spec(
            new ApiOperation("core", "listOrders", "GET", "/orders")))), Map.of());

        assertThat(match.calls()).singleElement().extracting(target -> target.operation().operationId())
            .isEqualTo("listOrders");
    }

    @Test
    @DisplayName("a route reaches its components with their children, the members they call and effects of actions")
    void shouldFollowRoutes() {
        final ApiCall load = call("OrderService", "load", "GET", "api/orders");
        final ApiCall save = call("OrderService", "save", "POST", "api/orders");
        final FrontendApplication frontend = new FrontendApplication("web", "test",
            List.of(new Route("orders", "OrderPage", null, false, List.of(), AT)),
            List.of(new FrontendComponent("OrderPage", "app-orders", AT, false, null, List.of("OrderList"),
                List.of(), List.of("action:[Orders] Load")),
                new FrontendComponent("OrderList", "app-order-list", AT, false, null, List.of(), List.of(),
                    List.of())),
            List.of(new FrontendService("OrderService", AT, List.of(), Map.of("load", List.of(), "save",
                List.of()))),
            List.of(new StoreElement(StoreElement.Kind.EFFECT, "loadOrders$", AT, List.of("[Orders] Load"),
                List.of("OrderService.load"))),
            List.of(load, save), List.of());

        final FrontendReach.Reached reached = new FrontendReach().reach(frontend, frontend.routes().getFirst());

        assertThat(reached.components()).containsExactly("OrderPage", "OrderList");
        assertThat(reached.calls()).containsExactly(load);
        assertThat(new FrontendReach().unreachable(frontend)).containsExactly(save);
    }

    @Test
    @DisplayName("takes an operation found in two specifications with one endpoint as no ambiguous call")
    void shouldTakeACopiedOperationAsOne() {
        final ApiCall load = call("ApiService", "load", "GET", "api/core/orders/{…}");
        final FrontendApplication frontend = frontend(List.of(load), List.of(new FrontendComponent("OrderPage",
            "app-order", AT, false, null, List.of(), List.of("ApiService"), List.of("ApiService.load"))));
        final ApiOperation query = new ApiOperation("query", "getOrder", "GET", "/orders/{id}");
        final ApiOperation extended = new ApiOperation("extended", "getOrder", "GET", "/orders/{orderId}");

        final ApiMatch match = matching.match(frontend, List.of(new PrefixMapping("/api/core", "core", "")),
            Map.of("core", List.of(spec(query), spec(extended))), Map.of("core", List.of(new ApiEndpoint("core",
                "GET", "/orders/{id}", "OrderController", "getOrder"))));

        assertThat(match.findings()).extracting(ApiFinding::kind).doesNotContain(ApiFinding.Kind.AMBIGUOUS,
            ApiFinding.Kind.UNUSED_OPERATION);
        assertThat(match.calls()).singleElement().satisfies(target -> assertThat(target.endpoint()).isNotNull());
    }

    @Test
    @DisplayName("normalises paths and compares placeholders of any form")
    void shouldNormalisePaths() {
        assertThat(ApiPaths.normalise("http://localhost:8080//api/x/?a=1")).isEqualTo("/api/x");
        assertThat(ApiPaths.shape("/apps/{app}/types/:id/<name>")).isEqualTo("/apps/{}/types/{}/{}");
        assertThat(new PrefixMapping("/api/core/", "core", "").forward("/api/core/orders")).isEqualTo("/orders");
        assertThat(new PrefixMapping("/api", "dddlens", null).forward("/api/query")).isEqualTo("/api/query");
    }

    private static ApiCall call(final String owner, final String member, final String verb, final String path) {
        return new ApiCall(owner, member, verb, path.replace("${id}", "{}"), null, null, AT, false);
    }

    private static ApiSpecification spec(final ApiOperation... operations) {
        return new ApiSpecification("core", "core.yaml", List.of(operations));
    }

    private static FrontendApplication frontend(final List<ApiCall> calls,
            final List<FrontendComponent> components) {
        return new FrontendApplication("web", "test", List.of(new Route("orders", "OrderPage", null, false,
            List.of(), AT)), components, List.of(new FrontendService("ApiService", AT, List.of(), Map.of())),
            List.of(), calls, List.of());
    }
}
