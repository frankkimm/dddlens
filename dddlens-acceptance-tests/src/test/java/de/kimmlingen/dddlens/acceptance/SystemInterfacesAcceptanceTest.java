package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Finds the interfaces of the system in the code: the example {@code order-spring} offers REST and web endpoints,
 * calls the billing service with a Feign client and a partner with a constant address, sends and receives JMS
 * messages and stores its orders with JPA and Spring Data; {@code billing-spring} answers the calls and the
 * messages. Nothing is declared in the workspace file.
 */
@DisplayName("Interfaces of the system found in the code")
class SystemInterfacesAcceptanceTest {

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json");

    private static final String ORDERS = """
          - name: order-spring
            analysis: com.example.examples:order-spring:1.0
            config: %1$s/order-spring/dddlens.yaml
        """;

    private static final String BILLING = """
          - name: billing
            analysis: com.example.examples:billing-spring:1.0
            config: %1$s/billing-spring/dddlens.yaml
        """;

    @Test
    @DisplayName("shows the endpoints, clients, channels and the database of one application")
    void shouldFindTheInterfacesOfOneApplication() throws IOException {
        final WorkspaceResult result = run("system-interfaces", "version: 1\napplications:\n" + ORDERS);

        assertThat(result.successful()).isTrue();
        final Path output = Examples.output("system-interfaces").resolve("system");
        final JsonNode orders = participant(output, "order-spring");
        assertThat(offered(orders)).contains(
            "com.example.orders.web.OrderRestController rest GET /api/orders/{id}",
            "com.example.orders.web.OrderRestController rest POST /api/orders",
            "com.example.orders.web.OrderRestController rest DELETE /api/orders/{id}",
            "com.example.orders.web.OrderRestController rest ANY /api/orders/search",
            "com.example.orders.web.OrderRestController rest ANY /api/orders/find",
            "com.example.orders.web.OrderRestController rest GET /api/orders/${orders.export-path}/csv",
            "com.example.orders.web.OrderPageController rest GET /orders page",
            "com.example.orders.web.OrderPageController rest GET /orders/{id}/data",
            "com.example.orders.web.LegacyPageController web GET / page",
            "com.example.orders.web.StatusResource rest GET /status",
            "com.example.orders.api.OrdersApi java-api GET /v1/orders/{id}");
        assertThat(offered(orders)).filteredOn(entry -> entry.contains("/v1/orders")).hasSize(1);
        assertThat(orders.path("clients").findValuesAsText("client")).contains(
            "com.example.orders.client.PaymentClient", "com.example.orders.client.RoutingClient",
            "com.example.orders.client.AuditClient");
        assertThat(orders.path("channels").toString()).contains("payments.completed", "orders.placed");
        assertThat(orders.path("database").path("access").toString()).isEqualTo("[\"jpa\",\"spring-data\"]");
        final String report = Files.readString(output.resolve("index.html"), StandardCharsets.UTF_8);
        assertThat(report).contains("target-unknown", "channel-unnamed", "http://routing.example.com:8080");
        GoldenFiles.assertMatches(output, "system-interfaces/order-spring", OUTPUTS);
    }

    @Test
    @DisplayName("connects two applications over HTTP and message channels without declarations")
    void shouldConnectTheApplications() throws IOException {
        final WorkspaceResult result = run("system-interfaces-workspace", "version: 1\napplications:\n" + ORDERS
            + BILLING);

        assertThat(result.successful()).isTrue();
        final Path output = Examples.output("system-interfaces-workspace").resolve("system");
        final JsonNode system = new ObjectMapper().readTree(output.resolve("system.json").toFile());
        assertThat(system.path("interfaceRelations").toString())
            .contains("\"participant\":\"billing\",\"interface\":\"com.example.billing.web.PaymentController\"");
        assertThat(system.path("channelRelations").toString())
            .contains("{\"from\":\"order-spring\",\"to\":\"billing\",\"channel\":\"orders.placed\","
                + "\"technology\":\"jms\",\"basis\":\"code-name\"}")
            .contains("{\"from\":\"billing\",\"to\":\"order-spring\",\"channel\":\"payments.completed\","
                + "\"technology\":\"jms\",\"basis\":\"code-name\"}");
        GoldenFiles.assertMatches(output, "system-interfaces/workspace", OUTPUTS);

        // The view of placing an order continues into billing: through REST to the use case behind the called
        // operation, up to its table, and through the channel to its receiver.
        final Path orders = Examples.output("system-interfaces-workspace").resolve("order-spring");
        assertThat(continuations(orders)).containsExactly(
            "OrderService -> billing/CERTAIN/PaymentService [payments]",
            "OrderService -> billing/ASYNC/OrderPlacedListener []");
        GoldenFiles.assertMatches(orders.resolve("use-cases"), "system-interfaces/workspace-use-cases",
            Set.of(".nomnoml", ".puml"));

        // A run of order-spring alone still continues into billing, which it analyses without writing its outputs.
        final Path billingModel = Examples.output("system-interfaces-workspace").resolve("billing/model.json");
        final long billingWritten = Files.getLastModifiedTime(billingModel).toMillis();
        final WorkspaceResult alone = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(Examples.output("system-interfaces-workspace")
                .resolve("dddlens-workspace.yaml"), Set.of("order-spring"), null, null));
        assertThat(alone.successful()).isTrue();
        assertThat(continuations(orders)).containsExactly(
            "OrderService -> billing/CERTAIN/PaymentService [payments]",
            "OrderService -> billing/ASYNC/OrderPlacedListener []");
        GoldenFiles.assertMatches(orders.resolve("use-cases"), "system-interfaces/workspace-use-cases",
            Set.of(".nomnoml", ".puml"));
        assertThat(Files.getLastModifiedTime(billingModel).toMillis()).isEqualTo(billingWritten);
    }

    /** The continuations of the use cases in the model export, one line each. */
    private static List<String> continuations(final Path output) throws IOException {
        final JsonNode useCases = new ObjectMapper().readTree(output.resolve("model.json").toFile()).path("useCases");
        final List<String> continuations = new ArrayList<>();
        for (final JsonNode useCase : useCases) {
            for (final JsonNode continuation : useCase.path("continuations")) {
                for (final JsonNode continued : continuation.path("useCases")) {
                    continuations.add(useCase.path("entry").asText().replaceAll(".*\\.", "") + " -> "
                        + continuation.path("application").asText() + "/" + continuation.path("certainty").asText()
                        + "/" + continued.path("entry").asText().replaceAll(".*\\.", "") + " "
                        + continued.path("endpoints").findValuesAsText("name"));
                }
            }
        }
        return continuations;
    }

    @Test
    @DisplayName("takes the declared database and relationship instead of the ones found in the code")
    void shouldPreferDeclarations() throws IOException {
        final WorkspaceResult result = run("system-interfaces-declared", "version: 1\napplications:\n" + ORDERS
            + BILLING + """
            externalSystems:
              - name: orders-db
                kind: database
            relations:
              - from: order-spring
                client: PaymentClient
                to: billing
              - from: orders-db
                to: order-spring
            """);

        assertThat(result.successful()).isTrue();
        final Path output = Examples.output("system-interfaces-declared").resolve("system");
        final JsonNode system = new ObjectMapper().readTree(output.resolve("system.json").toFile());
        assertThat(system.path("participants").findValuesAsText("name")).contains("orders-db")
            .doesNotContain("order-spring database");
        assertThat(system.path("interfaceRelations").findValues("source").stream()
            .filter(source -> "declared".equals(source.path("type").asText())).count()).isEqualTo(2);
        assertThat(system.path("interfaceRelations").toString().split("\"client\":\"com.example.orders.client"
            + ".PaymentClient\"", -1)).hasSize(2);
    }

    private static JsonNode participant(final Path output, final String name) throws IOException {
        final JsonNode system = new ObjectMapper().readTree(output.resolve("system.json").toFile());
        for (final JsonNode participant : system.path("participants")) {
            if (name.equals(participant.path("name").asText())) {
                return participant;
            }
        }
        throw new AssertionError("no participant " + name);
    }

    /**
     * Offered endpoints as texts {@code adapter-or-interface kind METHOD path [page]}.
     */
    private static List<String> offered(final JsonNode participant) {
        final List<String> result = new ArrayList<>();
        for (final JsonNode offered : participant.path("offered")) {
            final String kind = offered.path("kind").asText("java-api");
            for (final JsonNode operation : offered.path("operations")) {
                final JsonNode http = operation.path("http");
                if (!http.isMissingNode()) {
                    result.add(offered.path("interface").asText() + " " + kind + " " + http.path("method").asText()
                        + " " + http.path("path").asText() + (http.path("page").asBoolean() ? " page" : ""));
                }
            }
        }
        return result;
    }

    private static WorkspaceResult run(final String folder, final String content) throws IOException {
        return new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(write(folder, content), null, null, null));
    }

    private static Path write(final String folder, final String content) throws IOException {
        final Path directory = Examples.output(folder);
        if (Files.isDirectory(directory.resolve("system"))) {
            try (Stream<Path> files = Files.walk(directory.resolve("system"))) {
                files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
            }
        }
        Files.createDirectories(directory);
        return Files.writeString(directory.resolve("dddlens-workspace.yaml"),
            content.formatted(examples().toString().replace('\\', '/')), StandardCharsets.UTF_8);
    }

    private static Path examples() {
        return Examples.classes("payment").getParent().getParent().getParent().toAbsolutePath().normalize();
    }
}
