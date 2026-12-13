package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Messages, errors and variables of a process")
class ProcessConnectionsTest {

    private static ProcessFacts facts() {
        final Process order = new Process("order", "Order", true, List.of(
            new ProcessElement("paid", "Paid", ElementKind.INTERMEDIATE_CATCH_EVENT, EventDefinition.MESSAGE, null,
                null, null, null, null, null, "Message_paid", null, Set.of("amount"), null),
            new ProcessElement("shipped", "Shipped", ElementKind.INTERMEDIATE_CATCH_EVENT, EventDefinition.MESSAGE,
                null, null, null, null, null, null, "Message_shipped", null, null, Set.of("parcel")),
            new ProcessElement("failed", "Failed", ElementKind.END_EVENT, EventDefinition.ERROR, null, null, null,
                null, null, null, null, "Error_stock", null, null)), List.of());
        final ProcessModel model = new ProcessModel(new ProcessModel.Origin("orders", null), "order.bpmn",
            List.of(order), List.of(), List.of(), List.of(new ProcessMessage("Message_paid", "Order Paid", null),
                new ProcessMessage("Message_shipped", "parcel.shipped", null)), List.of(new ProcessError(
                    "Error_stock", "Stock", "NO_STOCK")), true, List.of(), "");
        final ProcessCode code = new ProcessCode(List.of(), List.of(), List.of(
            new ProcessCodeUse(TypeRef.of("a.Payments"), "pay", ProcessCodeUse.Kind.PUBLISHES_MESSAGE, "Order Paid",
                TypeSource.LITERAL),
            new ProcessCodeUse(TypeRef.of("a.Stock"), "", ProcessCodeUse.Kind.THROWS_ERROR, "NO_STOCK",
                TypeSource.CONSTANT),
            new ProcessCodeUse(TypeRef.of("a.Payments"), "pay", ProcessCodeUse.Kind.WRITES_VARIABLE, "amount",
                TypeSource.LITERAL),
            new ProcessCodeUse(TypeRef.of("a.Payments"), "pay", ProcessCodeUse.Kind.WRITES_VARIABLE, "unused",
                TypeSource.LITERAL)), List.of());
        return ProcessAssembly.assemble("orders", List.of(model), code, new ArrayList<>());
    }

    @Test
    @DisplayName("connects a message to a channel by name and by the configuration, which wins")
    void shouldLinkMessages() {
        final ProcessFacts facts = facts();

        final List<MessageLink> links = ProcessMessages.link(facts, List.of("orderpaid", "parcels"),
            List.of(new ProcessMessages.Mapping("parcel.shipped", "", "parcels.yaml#shipped")));

        assertThat(links).containsExactly(
            new MessageLink("order", "Order Paid", "orderpaid", null, MessageLink.Basis.NAME),
            new MessageLink("order", "parcel.shipped", null, "parcels.yaml#shipped", MessageLink.Basis.CONFIGURATION));
        assertThat(ProcessMessages.link(facts, null, null)).isEmpty();
        assertThat(facts.withMessages(links).message("order", "Order Paid")).contains(links.getFirst());
        assertThat(MessageLink.Basis.CONFIGURATION.label()).isEqualTo("configuration");
        assertThatThrownBy(() -> new MessageLink("order", "x", "a", "b", MessageLink.Basis.NAME))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MessageLink("order", " ", "a", null, MessageLink.Basis.NAME))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessMessages.Mapping(null, "a", null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("collects senders, throwers, readers and writers of the leading version")
    void shouldCollectTheConnections() {
        final ProcessFacts facts = facts();
        final ProcessFacts.ProcessEntry entry = facts.entry("order").orElseThrow();

        final ProcessConnections connections = ProcessConnections.of(facts.withMessages(List.of(new MessageLink(
            "order", "Order Paid", "orderpaid", null, MessageLink.Basis.NAME))), entry);

        assertThat(connections.messages()).hasSize(2).first().satisfies(message -> {
            assertThat(message.name()).isEqualTo("Order Paid");
            assertThat(message.elements()).containsExactly("paid");
            assertThat(message.waits()).isTrue();
            assertThat(message.external()).isFalse();
            assertThat(message.senders()).containsExactly("a.Payments#pay");
            assertThat(message.link().channel()).isEqualTo("orderpaid");
        });
        assertThat(connections.messages().get(1).senders()).isEmpty();
        assertThat(connections.errors()).singleElement().satisfies(error -> {
            assertThat(error.code()).isEqualTo("NO_STOCK");
            assertThat(error.throwers()).containsExactly("a.Stock");
        });
        assertThat(connections.variables()).extracting(ProcessConnections.VariableUse::name)
            .containsExactly("amount", "parcel");
        assertThat(connections.variables().getFirst().writers()).containsExactly("a.Payments#pay");
        assertThat(connections.variables().get(1).writers()).containsExactly("shipped");
    }
}
