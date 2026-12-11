package de.kimmlingen.dddlens.domain.system;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.api.AddressTemplate;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.api.MessageOperation;
import de.kimmlingen.dddlens.domain.api.MessageOperation.Direction;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelAssignmentServiceTest {

    private static final Technology JMS = Technology.ofLabel("jms");
    private static final TypeRef SENDER = TypeRef.of("com.example.shop.OrderSender");

    private static final ContractChannel ORDERS = new ContractChannel("orderEvents",
        AddressTemplate.of("shop.{region}.orders"), null, null,
        List.of(new ContractMessage("OrderPlaced", null, "OrderPlacedPayload", null)));
    private static final ContractChannel INVOICES = new ContractChannel("invoices", AddressTemplate.of("invoices"),
        null, null, List.of(new ContractMessage("InvoiceIssued", null, null, null)));
    private static final ApiSpecification SHOP = new ApiSpecification("Shop events", "shop.yaml", null,
        List.of(ORDERS, INVOICES), List.of(new MessageOperation("publish", Direction.SEND, "orderEvents", null)));

    private final ChannelAssignmentService service = new ChannelAssignmentService();

    @Test
    @DisplayName("takes the contract channel the workspace names before message type and address")
    void shouldPreferTheWorkspace() {
        final MessageChannel channel = typed(MessageChannel.of("shop.eu.orders", JMS, Flow.OUT, SENDER, "send"),
            "InvoiceIssued");

        final ChannelAssignmentService.Result result = service.assign("shop", List.of(channel),
            Map.of("shop", List.of(SHOP)), Map.of("shop.eu.orders", "Shop events#invoices"));

        assertThat(result.assignments()).containsExactly(
            new ChannelAssignment("shop", "shop.eu.orders", "Shop events", "invoices", Basis.WORKSPACE));
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("takes the message type before the address and reports types without message")
    void shouldPreferTheMessageType() {
        final MessageChannel channel = typed(MessageChannel.of("invoices", JMS, Flow.OUT, SENDER, "send"),
            "OrderPlacedDto", "Unknown");

        final ChannelAssignmentService.Result result = service.assign("shop", List.of(channel),
            Map.of("shop", List.of(SHOP)), Map.of());

        assertThat(result.assignments()).extracting(ChannelAssignment::contractChannel, ChannelAssignment::basis)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("orderEvents", Basis.MESSAGE_TYPE));
        assertThat(result.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.MESSAGE_TYPE_UNMATCHED);
    }

    @Test
    @DisplayName("matches the address template with a fixed value of the configuration key")
    void shouldMatchTheAddress() {
        final MessageChannel channel = MessageChannel.configured(new ConfigurationValue("orders.address",
            Map.of("", "shop.eu.orders")), JMS, Flow.OUT, SENDER, "send");

        final ChannelAssignmentService.Result result = service.assign("shop", List.of(channel),
            Map.of("shop", List.of(SHOP)), Map.of());

        assertThat(result.assignments()).containsExactly(
            new ChannelAssignment("shop", "orders.address", "Shop events", "orderEvents", Basis.ADDRESS));
    }

    @Test
    @DisplayName("lets the operations decide between several fitting channels, seen from the listing application")
    void shouldDecideByDirection() {
        final ContractChannel copy = new ContractChannel("orderCopies", AddressTemplate.of("shop.{region}.orders"),
            null, null, List.of());
        final ApiSpecification spec = new ApiSpecification("Shop events", "shop.yaml", null, List.of(ORDERS, copy),
            List.of(new MessageOperation("publish", Direction.SEND, "orderEvents", null),
                new MessageOperation("copy", Direction.RECEIVE, "orderCopies", null)));
        final MessageChannel sent = MessageChannel.of("shop.eu.orders", JMS, Flow.OUT, SENDER, "send");
        final MessageChannel received = MessageChannel.of("shop.eu.orders", JMS, Flow.IN,
            TypeRef.of("com.example.billing.OrderListener"), "on");

        assertThat(service.assign("shop", List.of(sent), Map.of("shop", List.of(spec)), Map.of()).assignments())
            .extracting(ChannelAssignment::contractChannel).containsExactly("orderEvents");
        // an application that does not list the contract sees the operations turned round
        assertThat(service.assign("billing", List.of(received), Map.of("shop", List.of(spec)), Map.of())
            .assignments()).extracting(ChannelAssignment::contractChannel).containsExactly("orderEvents");
    }

    @Test
    @DisplayName("reports an ambiguous channel with the channels to choose from")
    void shouldReportAmbiguity() {
        final ApiSpecification other = new ApiSpecification("Other events", "other.yaml", null,
            List.of(new ContractChannel("orderEvents", AddressTemplate.of("shop.eu.orders"), null, null, null)),
            null);
        // received by an application listing neither contract: both channels fit the operations
        final MessageChannel channel = MessageChannel.of("shop.eu.orders", JMS, Flow.IN,
            TypeRef.of("com.example.billing.OrderListener"), "on");

        final ChannelAssignmentService.Result result = service.assign("billing", List.of(channel),
            Map.of("shop", List.of(SHOP), "other", List.of(other)), Map.of());

        assertThat(result.assignments()).isEmpty();
        assertThat(result.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.CHANNEL_AMBIGUOUS);
        assertThat(result.choices()).containsExactly(new ChannelChoice("billing", "shop.eu.orders",
            List.of("Other events#orderEvents", "Shop events#orderEvents")));
    }

    @Test
    @DisplayName("lets the address decide where the message type fits several channels")
    void shouldNarrowTheMessageTypeByAddress() {
        final ContractChannel archive = new ContractChannel("archive", AddressTemplate.of("archive"), null, null,
            List.of(new ContractMessage("OrderPlaced", null, "OrderPlacedPayload", null)));
        final ApiSpecification spec = new ApiSpecification("Shop events", "shop.yaml", null, List.of(ORDERS, archive),
            null);
        final MessageChannel channel = typed(MessageChannel.of("archive", JMS, Flow.OUT, SENDER, "send"),
            "OrderPlaced");

        final ChannelAssignmentService.Result result = service.assign("shop", List.of(channel),
            Map.of("shop", List.of(spec)), Map.of());

        assertThat(result.assignments()).containsExactly(
            new ChannelAssignment("shop", "archive", "Shop events", "archive", Basis.ADDRESS));
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("takes the channel of the contract the application lists itself where several fit")
    void shouldPreferTheOwnContract() {
        final ApiSpecification other = new ApiSpecification("Other events", "other.yaml", null,
            List.of(new ContractChannel("orderEvents", AddressTemplate.of("shop.eu.orders"), null, null, null)),
            null);
        final MessageChannel channel = MessageChannel.of("shop.eu.orders", JMS, Flow.OUT, SENDER, "send");

        final ChannelAssignmentService.Result result = service.assign("shop", List.of(channel),
            Map.of("shop", List.of(SHOP), "other", List.of(other)), Map.of());

        assertThat(result.assignments()).containsExactly(
            new ChannelAssignment("shop", "shop.eu.orders", "Shop events", "orderEvents", Basis.ADDRESS));
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("reports channels without contract only for applications with contracts")
    void shouldReportChannelsWithoutContract() {
        final MessageChannel channel = MessageChannel.of("audit", JMS, Flow.OUT, SENDER, "send");
        final MessageChannel unnamed = new MessageChannel(null, JMS, Flow.OUT, SENDER, "send");

        final ChannelAssignmentService.Result own = service.assign("shop", List.of(channel, unnamed),
            Map.of("shop", List.of(SHOP)), Map.of());
        final ChannelAssignmentService.Result foreign = service.assign("billing", List.of(channel),
            Map.of("shop", List.of(SHOP)), Map.of());

        assertThat(own.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.CHANNEL_WITHOUT_CONTRACT);
        assertThat(own.choices()).containsExactly(new ChannelChoice("shop", "audit", List.of("invoices",
            "orderEvents")));
        assertThat(foreign.findings()).isEmpty();
    }

    @Test
    @DisplayName("reports a workspace entry naming a channel no contract describes")
    void shouldReportAMissingDeclaredChannel() {
        final MessageChannel channel = MessageChannel.of("audit", JMS, Flow.OUT, SENDER, "send");

        final ChannelAssignmentService.Result result = service.assign("billing", List.of(channel),
            Map.of("shop", List.of(SHOP)), Map.of("audit", "auditEvents"));

        assertThat(result.assignments()).isEmpty();
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(SystemFinding.Category.CHANNEL_WITHOUT_CONTRACT);
            assertThat(finding.message()).contains("auditEvents");
        });
    }

    private static MessageChannel typed(final MessageChannel channel, final String... types) {
        return channel.withMessageTypes(java.util.Arrays.stream(types).map(type -> TypeRef.of("com.example." + type))
            .toList());
    }
}
