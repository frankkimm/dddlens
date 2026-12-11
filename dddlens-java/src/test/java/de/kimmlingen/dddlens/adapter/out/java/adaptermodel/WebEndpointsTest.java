package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.ClientFixtures;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.WebFixtures;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("WebEndpoints")
class WebEndpointsTest {

    private static CodeTypes code;

    private static JavaTechnologies endpoints;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        endpoints = new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("recognises controllers and resources by their annotations")
    void shouldRecogniseControllers() {
        assertThat(endpoints.controller(type(WebFixtures.OrdersController.class))).isTrue();
        assertThat(endpoints.controller(type(WebFixtures.PagesController.class))).isTrue();
        assertThat(endpoints.controller(type(WebFixtures.StatusResource.class))).isTrue();
        assertThat(endpoints.controller(type(WebFixtures.BaseController.class))).isFalse();
        assertThat(endpoints.controller(type(WebFixtures.GeneratedApi.class))).isFalse();
        assertThat(endpoints.controller(type(WebFixtures.Plain.class))).isFalse();
    }

    @Test
    @DisplayName("joins paths of class and method, one endpoint per path and HTTP method")
    void shouldReadSpringEndpoints() {
        assertThat(texts(endpoints.endpoints(type(WebFixtures.OrdersController.class)))).containsExactly(
            "GET /orders/{id}", "GET /v2/orders/{id}", "POST /orders", "POST /v2/orders", "PUT /orders/{id}",
            "PUT /v2/orders/{id}", "PATCH /orders/{id}", "PATCH /v2/orders/{id}", "DELETE /orders/{id}",
            "DELETE /v2/orders/{id}", "ANY /orders/all", "ANY /v2/orders/all", "GET /orders/search",
            "POST /orders/search", "GET /v2/orders/search", "POST /v2/orders/search",
            "GET /orders/${export.path}/csv", "GET /v2/orders/${export.path}/csv");
    }

    @Test
    @DisplayName("tells pages of a web user interface from data")
    void shouldTellPagesFromData() {
        assertThat(texts(endpoints.endpoints(type(WebFixtures.PagesController.class)))).containsExactly(
            "GET /pages page", "GET /pages/data", "GET /pages/entity", "POST /pages/form page");
        assertThat(texts(endpoints.endpoints(type(WebFixtures.DataController.class))))
            .containsExactly("GET /raw");
    }

    @Test
    @DisplayName("takes inherited endpoints and the class path of the superclass")
    void shouldInheritEndpoints() {
        assertThat(texts(endpoints.endpoints(type(WebFixtures.StartController.class))))
            .containsExactly("GET /base/ page", "GET /base/help page");
    }

    @Test
    @DisplayName("reads endpoints of methods that are not public, but not of private ones")
    void shouldReadMethodsThatAreNotPublic() throws ClassNotFoundException {
        assertThat(texts(endpoints.endpoints(code.find(WebFixtures.class.getName() + "$HiddenController")
            .orElseThrow()))).containsExactly("GET /hidden");
    }

    @Test
    @DisplayName("reads resources of Jakarta REST with and without interface")
    void shouldReadJakartaResources() {
        assertThat(texts(endpoints.endpoints(type(WebFixtures.StatusResource.class))))
            .containsExactly("GET /status", "POST /status/restart");
        assertThat(texts(endpoints.endpoints(type(WebFixtures.GeneratedResource.class))))
            .containsExactly("GET /api/read");
    }

    @Test
    @DisplayName("reads the operations of a declared client with the path of its declaration")
    void shouldReadClientOperations() {
        assertThat(texts(endpoints.clientOperations(type(ClientFixtures.StockClient.class), "/stock")))
            .containsExactly("GET /stock/{item}", "POST /stock/reservations");
        assertThat(texts(endpoints.clientOperations(type(ClientFixtures.BillingClient.class), null)))
            .containsExactly("POST /payments");
        assertThat(texts(endpoints.clientOperations(type(WebFixtures.GeneratedApi.class), null)))
            .containsExactly("GET /api/read");
    }

    private static net.bytebuddy.description.type.TypeDescription type(final Class<?> fixture) {
        return SystemFixtureTypes.type(code, fixture);
    }

    private static List<String> texts(final List<Operation> operations) {
        return operations.stream().map(Operation::http).map(WebEndpointsTest::text).toList();
    }

    private static String text(final HttpEndpoint endpoint) {
        return endpoint.method() + " " + endpoint.path() + (endpoint.page() ? " page" : "");
    }
}
