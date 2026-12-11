package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiFinding;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrontendJson")
class FrontendJsonTest {

    private static final SourceLocation AT = new SourceLocation("src/app/orders.service.ts", 12);

    @Test
    @DisplayName("reads back what it writes: routes, components, services, store, calls and the match")
    void shouldReadBackWhatItWrites() throws Exception {
        final ApiCall call = new ApiCall("OrdersService", "order", "GET", "/api/orders/{…}", null, null, AT, false);
        final ApiCall generated = new ApiCall("OrdersClient", "getOrder", "GET", null, "unknown", null, AT, true);
        final ApiOperation operation = new ApiOperation("orders", "getOrder", "GET", "/orders/{id}");
        final ApiOperation unused = new ApiOperation("orders", "listOrders", "GET", "/orders");
        final ApiEndpoint endpoint = new ApiEndpoint("shop", "GET", "/orders/{id}", "com.shop.OrdersController",
            "getOrder", "com.shop.OrdersApi");
        final FrontendApplication read = new FrontendApplication("web", "typescript-angular", List.of(
            new Route("orders", "OrdersPage", null, false, List.of(new Route("orders/:id", "OrderPage", null, true,
                List.of(), AT)), AT), new Route("", null, "orders", false, List.of(), AT)),
            List.of(new FrontendComponent("OrdersPage", "shop-orders", AT, false, null, List.of("acme-table"),
                List.of("OrdersService"), List.of("OrdersService.order", "action:[Orders] Load")),
                new FrontendComponent("acme-table", "acme-table", null, true, null, List.of(), List.of(), List.of())),
            List.of(new FrontendService("OrdersService", AT, List.of("HttpClient"), Map.of("order", List.of()))),
            List.of(new StoreElement(StoreElement.Kind.EFFECT, "OrdersEffects.load$", AT, List.of("[Orders] Load"),
                List.of("OrdersService.order"))),
            List.of(call, generated), List.of("@acme/design-system"), List.of("AppComponent"));
        final AnalysedFrontend frontend = new AnalysedFrontend("web", read, Map.of("shop", List.of(
            new ApiSpecification("orders", "orders.yaml", List.of(operation, unused)))),
            new ApiMatch(List.of(new ApiMatch.CallTarget(call, "shop", operation, endpoint),
                new ApiMatch.CallTarget(generated, null, null, null)),
                List.of(new ApiMatch.OperationTarget("shop", operation, endpoint, List.of(call)),
                    new ApiMatch.OperationTarget("shop", unused, null, List.of())),
                List.of(new ApiFinding(ApiFinding.Kind.UNUSED_OPERATION, "listOrders", "no call uses it"))),
            List.of());
        final ObjectMapper mapper = new ObjectMapper();

        final AnalysedFrontend back = FrontendJson.read(mapper.readTree(mapper.writeValueAsString(
            FrontendJson.write(frontend))));

        assertThat(back).isEqualTo(frontend);
    }

    @Test
    @DisplayName("reads back a frontend that could not be read, with its problems")
    void shouldReadBackAnUnreadFrontend() throws Exception {
        final AnalysedFrontend frontend = new AnalysedFrontend("web", null, Map.of(), null,
            List.of("no reader knows the project"));
        final ObjectMapper mapper = new ObjectMapper();

        assertThat(FrontendJson.read(mapper.readTree(mapper.writeValueAsString(FrontendJson.write(frontend)))))
            .isEqualTo(frontend);
    }
}
