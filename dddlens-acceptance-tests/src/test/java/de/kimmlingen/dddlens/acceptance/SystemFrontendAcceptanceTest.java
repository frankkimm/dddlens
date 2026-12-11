package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.recording.model.PrefixCommand;
import de.kimmlingen.dddlens.application.recording.model.PrefixResult;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.api.ApiFinding;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The example web shop as frontend of the example system: its calls reach the order and the payment service through
 * their specifications, and what does not fit is a finding.
 */
@DisplayName("The example web shop in the example system")
class SystemFrontendAcceptanceTest {

    private static WorkspaceResult result;
    private static AnalysedFrontend shop;
    private static DddlensRunner runner;
    private static Path workspaceFile;

    @BeforeAll
    static void run() throws IOException {
        final Path examples = Examples.classes("payment").getParent().getParent().getParent().toAbsolutePath()
            .normalize();
        final Path folder = Examples.output("system-frontend");
        Files.createDirectories(folder);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order-adapters
                analysis: com.example.examples:order-adapters:1.0
                config: %1$s/order-adapters/dddlens.yaml
              - name: payment
                analysis: com.example.examples:payment:1.0
                config: %1$s/payment/dddlens.yaml
            frontends:
              - name: shop-web
                directory: %1$s/shop-web
                apis:
                  - %1$s/shop-web/api/orders-api.yaml
                  - %1$s/shop-web/api/payment-api.yaml
                prefixes:
                  - { prefix: /api/orders-service, application: order-adapters, rewrite: "" }
                  - { prefix: /api/payment-service, application: payment, rewrite: "" }
                httpWrappers:
                  - { class: Gateway, method: send, verb: DELETE, url: 1 }
            """.formatted(examples.toString().replace('\\', '/')), StandardCharsets.UTF_8);
        runner = new DddlensRunner(ExampleArtifactResolution.examples());
        result = runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, null, null));
        shop = result.frontends().getFirst();
        runner.openWorkspace().execute(workspace);
        workspaceFile = workspace;
    }

    @Test
    @DisplayName("sets, replaces and removes a prefix of the web shop in the workspace file")
    void shouldFixAPrefix() throws IOException {
        final PrefixResult added = runner.setPrefix().execute(new PrefixCommand("shop-web", "/api/billing",
            "payment", null));
        assertThat(added.prefixes()).extracting(PrefixMapping::prefix).containsExactly("/api/orders-service",
            "/api/payment-service", "/api/billing");
        assertThat(Files.readString(workspaceFile, StandardCharsets.UTF_8))
            .contains("{ prefix: /api/billing, application: payment }")
            .contains("httpWrappers:");
        final View.Frontend view = (View.Frontend) runner.loadView().execute(new ViewQuery.Frontend("shop-web"));
        assertThat(view.prefixes()).extracting(PrefixMapping::application).contains("payment");
        assertThat(view.applications()).containsExactly("order-adapters", "payment");

        final PrefixResult replaced = runner.setPrefix().execute(new PrefixCommand("shop-web", "/api/billing",
            "order-adapters", ""));
        assertThat(replaced.prefixes()).filteredOn(prefix -> "/api/billing".equals(prefix.prefix())).singleElement()
            .satisfies(prefix -> assertThat(prefix.application()).isEqualTo("order-adapters"));

        final PrefixResult removed = runner.setPrefix().execute(new PrefixCommand("shop-web", "/api/billing", null,
            null));
        assertThat(removed.prefixes()).extracting(PrefixMapping::prefix).containsExactly("/api/orders-service",
            "/api/payment-service");
    }

    @Test
    @DisplayName("shows the web shop in the web UI: as caller in the system, with its routes, a route and an operation")
    void shouldShowTheWebShopInTheViews() {
        final View.System system = (View.System) runner.loadView().execute(new ViewQuery.System());
        assertThat(system.callers()).extracting(row -> row.ref().kind() + " " + row.ref().id())
            .contains("FRONTEND shop-web");

        final View.Frontend frontend = (View.Frontend) runner.loadView().execute(new ViewQuery.Frontend("shop-web"));
        assertThat(frontend.routes()).extracting(row -> row.ref().label())
            .contains("/orders", "/orders/:id", "/checkout");
        assertThat(frontend.operations()).anySatisfy(operation -> {
            assertThat(operation.ref().label()).isEqualTo("getOrder");
            assertThat(operation.endpoint().label()).isEqualTo("OrdersApi");
            assertThat(operation.handler()).isEqualTo("getOrder");
        });
        assertThat(frontend.missingPackages()).containsExactly("@acme/design-system");

        final View.Route checkout = (View.Route) runner.loadView().execute(new ViewQuery.Route("shop-web",
            "checkout"));
        assertThat(checkout.components()).contains("CheckoutPage", "acme-button (external)");
        assertThat(checkout.operations()).extracting(operation -> operation.ref().label())
            .containsExactlyInAnyOrder("placeOrder", "pay");

        final View.OperationDetail operation = (View.OperationDetail) runner.loadView().execute(
            new ViewQuery.Operation("Orders API#getOrder"));
        assertThat(operation.routes()).extracting(ElementRef::label).containsExactly("/orders/:id");
        assertThat(operation.calls()).extracting(View.CallRow::member).containsExactly("order");
        assertThat(operation.frontend().id()).isEqualTo("shop-web");
    }

    @Test
    @DisplayName("shows a service and a component of the web shop with routes, users, calls and their source")
    void shouldShowComponentsAndServices() {
        final View.FrontendElement service = (View.FrontendElement) runner.loadView().execute(
            new ViewQuery.FrontendElement("shop-web", "OrdersService"));
        assertThat(service.kind()).isEqualTo("SERVICE");
        assertThat(service.location()).startsWith("src/app/orders/orders.service.ts:");
        assertThat(service.uses()).extracting(ElementRef::id).contains("Gateway");
        assertThat(service.usedBy()).extracting(ElementRef::id).contains("OrdersPage", "OrdersEffects");
        assertThat(service.calls()).extracting(View.CallRow::member).contains("order");
        assertThat(service.routes()).extracting(ElementRef::label).contains("/orders");
        assertThat(service.nodes()).extracting(View.Node::id).contains("element:OrdersService", "element:Gateway");

        final View.FrontendElement page = (View.FrontendElement) runner.loadView().execute(
            new ViewQuery.FrontendElement("shop-web", "CheckoutPage"));
        assertThat(page.kind()).isEqualTo("COMPONENT");
        assertThat(page.uses()).extracting(ElementRef::label).contains("PaymentsStore", "Store (external)");

        final ReadSourceFileUseCase.Source source = runner.readSourceFile().execute("shop-web", "OrdersService");
        assertThat(source.path().replace('\\', '/')).endsWith("src/app/orders/orders.service.ts");
        assertThat(source.text().split("\\R")[source.line() - 1]).contains("class OrdersService");
        assertThatThrownBy(() -> runner.loadView().execute(new ViewQuery.FrontendElement("shop-web", "Missing")))
            .isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("gives each specification to the service whose endpoints serve it")
    void shouldAssignTheSpecifications() {
        assertThat(shop.problems()).isEmpty();
        assertThat(shop.specifications()).containsOnlyKeys("order-adapters", "payment");
    }

    @Test
    @DisplayName("matches requests, the generated client and the signal store with operations and endpoints")
    void shouldMatchTheCalls() {
        assertThat(shop.match().calls()).filteredOn(target -> target.endpoint() != null)
            .extracting(target -> target.call().owner() + "." + target.call().member() + " -> "
                + target.endpoint().adapterName() + "." + target.endpoint().method())
            .containsExactlyInAnyOrder("OrdersService.order -> OrdersController.getOrder",
                "placeOrder$.placeOrder$ -> OrdersController.placeOrder",
                "PaymentsStore.pay -> PaymentsController.pay");
    }

    @Test
    @DisplayName("finds the operation no call uses and the call without operation")
    void shouldFindWhatDoesNotFit() {
        assertThat(shop.match().findings()).extracting(ApiFinding::kind, ApiFinding::element).contains(
            org.assertj.core.groups.Tuple.tuple(ApiFinding.Kind.UNUSED_OPERATION, "listOrders"),
            org.assertj.core.groups.Tuple.tuple(ApiFinding.Kind.NO_ENDPOINT, "listOrders"));
        assertThat(shop.match().findings()).anySatisfy(finding -> {
            assertThat(finding.kind()).isEqualTo(ApiFinding.Kind.NO_ENDPOINT);
            assertThat(finding.reason()).contains("DELETE /api/orders-service/orders/{…}");
        });
    }

    @Test
    @DisplayName("connects the web shop with both services in the system and reports the missing design system")
    void shouldConnectTheWebShopInTheSystem() throws IOException {
        assertThat(result.system().failure()).isNull();
        final Path output = result.system().output();
        final JsonNode system = new ObjectMapper().readTree(output.resolve("system.json").toFile());

        assertThat(system.path("interfaceRelations")).filteredOn(relation -> "shop-web".equals(relation.path("from")
            .path("participant").asText())).extracting(relation -> relation.path("to").path("participant").asText())
            .contains("order-adapters", "payment");
        assertThat(Files.readString(result.system().report(), StandardCharsets.UTF_8))
            .contains("<h3>shop-web</h3>", "@acme/design-system");
    }

    @Test
    @DisplayName("draws the web shop with the backends it uses and each route down to the endpoints")
    void shouldDrawTheFrontendAndItsRoutes() throws IOException {
        final Path output = result.system().output();

        assertThat(Files.readString(output.resolve("frontend-shop-web.puml"), StandardCharsets.UTF_8))
            .contains("class \"/checkout\"", "class \"order-adapters\"", "class \"payment\"", ": 1 operation");
        assertThat(Files.readString(output.resolve("route-shop-web-checkout.puml"), StandardCharsets.UTF_8))
            .contains("class \"CheckoutPage\"", "class \"PaymentsStore\"", "class \"POST /payments\"",
                "class \"PaymentsController.pay\"", "class \"OrdersController.placeOrder\"");
        assertThat(output.resolve("route-shop-web-orders-id.nomnoml")).exists();
    }
}
