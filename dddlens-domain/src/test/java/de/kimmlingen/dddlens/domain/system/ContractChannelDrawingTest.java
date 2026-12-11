package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.api.AddressTemplate;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.usecase.EntryKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Handover;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.HandoverPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Drawing of a contract channel")
class ContractChannelDrawingTest {

    private static final MessageChannel.Technology JMS = MessageChannel.Technology.ofLabel("jms");

    @Test
    @DisplayName("shows senders with adapter and distribution, receivers with queues, and the paths of handovers")
    void shouldCollectWhatTheDrawingShows() {
        final ContractChannelDrawing drawing = ContractChannelDrawing.of(system()).get(0);

        assertThat(drawing.key()).isEqualTo("Shop events#orderEvents");
        assertThat(drawing.title()).isEqualTo("Order events");
        assertThat(drawing.address()).isEqualTo("shop.events");
        assertThat(drawing.messages()).containsExactly("OrderPlaced");
        assertThat(drawing.senders()).containsExactly(new ContractChannelDrawing.End("shop", false,
            "com.example.Sender", List.of("publish-subscribe")));
        assertThat(drawing.receivers()).containsExactly(
            new ContractChannelDrawing.End("audit", true, null, List.of("audit-queue")),
            new ContractChannelDrawing.End("billing", false, "com.example.billing.Listener", List.of("billing.orders")));
        assertThat(drawing.steps()).containsExactly(
            new ContractChannelDrawing.Step("shop", "com.example.application.PlaceOrder", "outbox",
                "com.example.application.DispatchEvents"),
            new ContractChannelDrawing.Step("shop", "com.example.application.DispatchEvents", null, "shop"));
        assertThat(drawing.steps().get(1).toParticipant()).isTrue();
        assertThat(drawing.steps().get(0).toParticipant()).isFalse();
    }

    @Test
    @DisplayName("has no drawings without contracts and falls back to the name of the channel as title")
    void shouldDefaultEmptyParts() {
        assertThat(ContractChannelDrawing.of(new SystemModel(List.of(), null, null, null, null, null, null,
            SystemContracts.NONE))).isEmpty();

        final ContractChannelDrawing drawing = new ContractChannelDrawing("Shop events", "orderEvents", " ", null,
            null, null, null, null);

        assertThat(drawing.title()).isEqualTo("orderEvents");
        assertThat(drawing.messages()).isEmpty();
        assertThat(drawing.senders()).isEmpty();
        assertThat(drawing.receivers()).isEmpty();
        assertThat(drawing.steps()).isEmpty();
        assertThat(new ContractChannelDrawing.End("shop", false, null, null).details()).isEmpty();
        assertThatThrownBy(() -> new ContractChannelDrawing.Step("shop", null, null, "shop"))
            .isInstanceOf(NullPointerException.class);
    }

    private static SystemModel system() {
        final ApiSpecification events = new ApiSpecification("Shop events", "events.yaml", null, List.of(
            new ContractChannel("orderEvents", AddressTemplate.of("shop.events"), "Order events", null,
                List.of(new ContractMessage("OrderPlaced", null, "OrderPlaced", null)))), List.of());
        final MessageChannel sent = new MessageChannel("shop.events", JMS, MessageChannel.Flow.OUT,
            TypeRef.of("com.example.Sender"), "send").withDestination(Destination.of(null,
                Destination.Distribution.PUBLISH_SUBSCRIBE));
        final MessageChannel received = new MessageChannel("billing.events", JMS, MessageChannel.Flow.IN,
            TypeRef.of("com.example.billing.Listener"), "receive").withDestination(new Destination(null, null,
                "billing.orders"));
        final EntryPoint place = useCase("PlaceOrder");
        final EntryPoint dispatch = useCase("DispatchEvents");
        final ExternalSystem audit = new ExternalSystem("audit", ExternalSystem.Kind.PARTNER, null);
        return new SystemModel(List.of(
            new ApplicationParticipant("shop", null, null, null, null, null, null, List.of(sent), null)
                .withHandoverPaths(List.of(new HandoverPath("shop.events", dispatch,
                    List.of(new Handover("outbox", place, dispatch)), List.of(place)))),
            new ApplicationParticipant("billing", null, null, null, null, null, null, List.of(received), null),
            new ExternalParticipant(audit)), null, null, null, null,
            List.of(new ChannelRelation("shop", "audit", "orderEvents", JMS, "Shop events#orderEvents",
                "audit-queue", ChannelRelation.Basis.WORKSPACE),
                new ChannelRelation("shop", "billing", "orderEvents", JMS, "Shop events#orderEvents", null,
                    ChannelRelation.Basis.WORKSPACE)), null,
            new SystemContracts(Map.of("shop", List.of(events), "billing", List.of(events)),
                List.of(new ChannelAssignment("shop", "shop.events", "Shop events", "orderEvents",
                    ChannelAssignment.Basis.ADDRESS),
                    new ChannelAssignment("billing", "billing.events", "Shop events", "orderEvents",
                        ChannelAssignment.Basis.WORKSPACE)), null));
    }

    private static EntryPoint useCase(final String name) {
        return new EntryPoint(EntryKind.USE_CASE, TypeRef.of("com.example.application." + name), null, null);
    }
}
