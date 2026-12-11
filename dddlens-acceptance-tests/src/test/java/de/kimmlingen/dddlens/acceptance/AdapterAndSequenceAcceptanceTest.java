package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Adapter and sequence diagrams of an application with REST adapter, JPA persistence, mappers and a schema.
 */
@DisplayName("Adapter and sequence diagrams")
class AdapterAndSequenceAcceptanceTest {

    @Test
    @DisplayName("renders adapter overviews, details per adapter and group and a sequence per writing service")
    void shouldRenderAdapterAndSequenceDiagrams() throws IOException {
        final GenerationResult result = Examples.run("order-adapters", "order-adapters", true);

        assertThat(result.successful()).as("findings: %s", result.findings()).isTrue();
        final Path output = Examples.output("order-adapters");
        assertThat(read(output, "adapter-in/adapter-in-overview.nomnoml"))
            .contains("[<API>OrdersApi <<Api>>]  <:-- [<CT>OrdersController <<Controller>>]")
            .contains("[<CT>OrdersController <<Controller>>]  -> [<AS>PlaceOrderUseCase <<ApplicationService>>]")
            .contains("[<CT>OrdersController <<Controller>>]  -> [<AS>FindOrderUseCase <<ApplicationService>>]")
            .doesNotContain("OrderRestMapper <<");
        assertThat(read(output, "adapter-in/adapter-in-OrdersController.nomnoml"))
            .contains("--[<label> <<is processed by>>] --> [<AS>PlaceOrderUseCase <<ApplicationService>>]")
            .contains("[<DC>FindOrderQuery <<Query>>]")
            .contains("[<CT>OrdersController <<Controller>>]  -[<label> Request] -> [<AM>PlaceOrderRequest <<ApiModel>>]")
            .contains("[<AM>PlaceOrderRequest <<ApiModel>>]  +-[<label> lines] - [<AM>LineModel <<ApiModel>>]")
            .contains("[<AM> LineKind <<ApiEnum>> |\nPRODUCT\nGIFT_WRAP\n]")
            .contains("--[<label> mapped by OrderRestMapper] --> [<DC>PlaceOrderCommand <<DomainCommand>>]");
        assertThat(read(output, "adapter-out/adapter-out-overview.nomnoml"))
            .contains("[<R>OrderRepository <<Repository>>]  <:-- [<AD>OrderPersistenceAdapter <<Adapter>>]")
            .contains("[<OS>PaymentPort <<OutboundService>>]  <:-- [<AD>PaymentClientAdapter <<Adapter>>]");
        assertThat(read(output, "adapter-out/adapter-out-Orders.nomnoml"))
            .contains("[<JR>OrderJpaRepository <<JpaRepository>>]  --[<label> uses] --> "
                + "[<JE>OrderEntity <<JpaEntity>>]")
            .contains("customer: String (customer_name)", "id: UUID (id, PK)", "tags: List<String> (order_tags)")
            .contains("[<TB> order_tags <<CollectionTable>> |\norder_id (foreign key)\ntag: String\n]")
            .contains("[<JE>OrderLineEntity <<JpaEntity>>]  -[<label> FK order_id] -> [<JE>OrderEntity <<JpaEntity>>]")
            .contains("[<JE>OrderEntity <<JpaEntity>>]  --[<label> mapped by OrderEntityMapper] --> "
                + "[<RM>OrderSummary <<ReadModel>>]")
            .contains("[<OS>OrderQueryPort <<OutboundService>>]  --[<label> <<reads from>>] --> "
                + "[<AR>Order <<AggregateRoot>>]");
        assertThat(read(output, "adapter-out/adapter-out-other.nomnoml"))
            .contains("[<AD>PaymentClientAdapter <<Adapter>>]  -> [<RC>PaymentRestClient <<RestClient>>]")
            .contains("+ PaymentResponse pay(PaymentRequest)")
            .contains("[<RC>PaymentRestClient <<RestClient>>]  -[<label> Request] -> "
                + "[<AM>PaymentRequest <<ApiModel>>]")
            .contains("[<AM>PaymentRequest <<ApiModel>>]  +-[<label> amount] - [<AM>Amount <<ApiModel>>]")
            .contains("[<AM>PaymentResponse <<ApiModel>>]  +-[<label> status] - [<AM>PaymentStatus <<ApiEnum>>]")
            .contains("[<I>OrderId <<Identity>>]  --[<label> mapped by PaymentMapper] --> "
                + "[<AM>PaymentRequest <<ApiModel>>]")
            .doesNotContain("OrderPersistenceAdapter");
        assertThat(output.resolve("sequences")).isDirectoryContaining(path -> path.endsWith("sequence-PlaceOrder.puml"))
            .isDirectoryNotContaining(path -> path.getFileName().toString().contains("FindOrder"));
        assertThat(read(output, "sequences/sequence-PlaceOrder.puml"))
            .contains("title Sequence PlaceOrder")
            .contains("participant \"PlaceOrderHandler\" as P1 <<ApplicationService>>")
            .contains("P1 -> P2 : place(OrderId, String, OrderLine)")
            .contains("participant \"OrderPersistenceAdapter\" as P3 <<Adapter>>")
            .contains("P1 -> P3 : save(Order) [OrderRepository]\nactivate P3\nP3 -> P4 : persist()\ndeactivate P3")
            .contains("participant \"OrderJpaRepository\" as P4 <<JpaRepository>>")
            .contains("P1 -> P2 : totalQuantity()")
            .contains(" : charge(OrderId, int) [PaymentPort]")
            .contains("<<RestClient>>", " : pay()");
        GoldenFiles.assertMatches(output, "order-adapters", Set.of(".nomnoml", ".puml"));
    }

    @Test
    @DisplayName("writes German labels and the legacy file names")
    void shouldRenderGermanLegacyNames() throws IOException {
        final GenerationResult result = Examples.run("order-adapters", "dddlens-de.yaml", "order-adapters-de", true);

        assertThat(result.successful()).as("findings: %s", result.findings()).isTrue();
        final Path output = Examples.output("order-adapters-de");
        assertThat(read(output, "adapter-in/adapter-in-uebersicht.puml")).contains("title In-Adapter Übersicht");
        assertThat(read(output, "adapter-out/adapter-out-Sonstige.nomnoml")).contains("PaymentClientAdapter");
        assertThat(read(output, "adapter-out/adapter-out-Orders.nomnoml"))
            .contains("order_id (Fremdschlüssel)", "--[<label> nutzt] -->", "<<liest aus>>");
        assertThat(read(output, "sequenzen/sequenz-PlaceOrder.puml")).contains("title Sequenz PlaceOrder",
            "<b>Legende</b>", "|= Rollen |= Schichten |= Module |", "d — Domäne");
    }

    private static String read(final Path output, final String file) throws IOException {
        return Examples.readWithoutOrigin(output.resolve(file));
    }
}
