package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.documentation.UnusedInterface;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UnusedInterfaces")
class UnusedInterfacesTest {

    private static final TypeRef ORDERS_API = TypeRef.of("com.example.orders.OrdersApi");
    private static final TypeRef QUERY_API = TypeRef.of("com.example.orders.OrdersQueryApi");
    private static final TypeRef BILLING_API = TypeRef.of("com.example.billing.PaymentsApi");
    private static final TypeRef CLIENT = TypeRef.of("com.example.shop.OrdersClient");

    private final UnusedInterfaces unused = new UnusedInterfaces();

    @Test
    @DisplayName("lists interfaces and received channels no relation reaches, sorted, and skips failed applications")
    void shouldListInterfacesWithoutRelation() {
        final SystemModel system = new SystemModel(List.of(
            application("orders", null, List.of(offered("orders", ORDERS_API), offered("orders", QUERY_API)),
                List.of(new MessageChannel("payments.done", new MessageChannel.Technology("JMS"), MessageChannel.Flow.IN,
                    QUERY_API, "on"), new MessageChannel("orders.sent", new MessageChannel.Technology("JMS"),
                    MessageChannel.Flow.OUT, QUERY_API, "send"))),
            application("broken", "build failed", List.of(offered("broken", BILLING_API)), List.of()),
            application("shop", null, List.of(), List.of())),
            List.of(new InterfaceRelation(new InterfaceRelation.End("shop", CLIENT),
                new InterfaceRelation.End("orders", ORDERS_API), new InterfaceRelation.Derived(List.of()))),
            null, null, null, null);

        assertThat(unused.find(system)).containsExactly(
            new UnusedInterface("orders", QUERY_API.qualifiedName(), UnusedInterface.Certainty.UNUSED),
            new UnusedInterface("orders", "payments.done", UnusedInterface.Certainty.UNUSED));
        assertThat(unused.of(system, "shop")).isEmpty();
    }

    @Test
    @DisplayName("names the consumer undetermined when a declared relation names no interface of the application")
    void shouldMarkUndeterminedConsumers() {
        final SystemModel system = new SystemModel(List.of(
            application("orders", null, List.of(offered("orders", ORDERS_API)), List.of(new MessageChannel(
                "payments.done", new MessageChannel.Technology("JMS"), MessageChannel.Flow.IN, ORDERS_API, "on")))),
            List.of(new InterfaceRelation(new InterfaceRelation.End("shop", null), new InterfaceRelation.End("orders",
                null), new InterfaceRelation.Declared(null))), null, null, null,
            List.of(new ChannelRelation("billing", "orders", "payments.done", new MessageChannel.Technology("JMS"))));

        assertThat(unused.find(system)).containsExactly(new UnusedInterface("orders", ORDERS_API.qualifiedName(),
            UnusedInterface.Certainty.CONSUMER_UNDETERMINED));
    }

    private static SystemParticipant application(final String name, final String failure,
            final List<OfferedInterface> offered, final List<MessageChannel> channels) {
        return new SystemParticipant.ApplicationParticipant(name, failure, offered, List.of(), null, null, null,
            channels, null);
    }

    private static OfferedInterface offered(final String application, final TypeRef type) {
        return new OfferedInterface(application, type, TypeRef.of(type.qualifiedName() + "Resource"), List.of());
    }
}
