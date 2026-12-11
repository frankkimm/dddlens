package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Interfaces of the adapter model")
class AdapterInterfacesTest {

    private static final TypeRef ADAPTER = TypeRef.of("com.example.web.OrdersController");

    @Test
    @DisplayName("names the kinds of interfaces and reads them back")
    void shouldNameKinds() {
        assertThat(InterfaceKind.JAVA_API.label()).isEqualTo("java-api");
        assertThat(InterfaceKind.ofLabel("REST")).isEqualTo(InterfaceKind.REST);
        assertThat(InterfaceKind.ofLabel(" web ")).isEqualTo(InterfaceKind.WEB);
        assertThat(InterfaceKind.ofLabel(null)).isEqualTo(InterfaceKind.JAVA_API);
        assertThat(InterfaceKind.ofLabel("grpc")).isEqualTo(InterfaceKind.JAVA_API);
    }

    @Test
    @DisplayName("derives the kind of an inbound adapter from its own endpoints")
    void shouldDeriveKind() {
        final Operation data = new Operation("get", "Order", List.of(), new HttpEndpoint("GET", "/o", ""));
        final Operation page = new Operation("show", "String", List.of(), new HttpEndpoint("GET", "/p", "", true));

        assertThat(InboundAdapterInfo.kindOf(List.of(page, data))).isEqualTo(InterfaceKind.REST);
        assertThat(InboundAdapterInfo.kindOf(List.of(page))).isEqualTo(InterfaceKind.WEB);
        assertThat(InboundAdapterInfo.kindOf(List.of(new Operation("x", "void", List.of())))).isEqualTo(
            InterfaceKind.JAVA_API);
        assertThat(InboundAdapterInfo.kindOf(null)).isEqualTo(InterfaceKind.JAVA_API);
        assertThat(new InboundAdapterInfo(ADAPTER, null, null, null, null, null, List.of(page), null, null).kind())
            .isEqualTo(InterfaceKind.WEB);
        assertThat(new InboundAdapterInfo(ADAPTER, null, null, null, null).endpoints()).isEmpty();
    }

    @Test
    @DisplayName("keeps the page flag of an endpoint when the type path changes")
    void shouldKeepPageFlag() {
        final HttpEndpoint page = new HttpEndpoint("get", "/a", "/b", true);

        assertThat(page.withTypePath("/c")).isEqualTo(new HttpEndpoint("GET", "/c", "/b", true));
        assertThat(new HttpEndpoint("GET", "/a", "").page()).isFalse();
    }

    @Test
    @DisplayName("normalises message channels and orders them")
    void shouldNormaliseChannels() {
        final MessageChannel unnamed = new MessageChannel(" ", new Technology("KAFKA"), Flow.OUT, ADAPTER, null);
        final MessageChannel named = new MessageChannel(" orders ", new Technology("JMS"), Flow.IN, ADAPTER, "on");

        assertThat(unnamed.named()).isFalse();
        assertThat(unnamed.location()).isEqualTo(ADAPTER.qualifiedName());
        assertThat(named.name()).isEqualTo("orders");
        assertThat(named.location()).isEqualTo(ADAPTER.qualifiedName() + "#on");
        assertThat(unnamed).isLessThan(named);
        assertThat(Technology.ofLabel("Rabbit")).isEqualTo(new Technology("RABBIT"));
        assertThat(Technology.ofLabel(null)).isEqualTo(Technology.UNKNOWN);
        assertThat(Flow.IN.label()).isEqualTo("in");
    }

    @Test
    @DisplayName("needs at least one kind of database access and names them")
    void shouldDescribeDatabaseUse() {
        final DatabaseUse use = new DatabaseUse(new TreeSet<>(Set.of(new Access("MYBATIS", "MyBatis", 40), new Access("JPA", "JPA", 10))), null);

        assertThat(use.accessText()).isEqualTo("JPA, MyBatis");
        assertThat(new Access("SPRING_DATA", "Spring Data", 20).label()).isEqualTo("spring-data");
        assertThat(use.evidence()).isEmpty();
        assertThatThrownBy(() -> new DatabaseUse(new TreeSet<>(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("collects the channels of the application and keeps clients outside the adapters")
    void shouldCollectChannelsAndClients() {
        final MessageChannel in = new MessageChannel("a", new Technology("JMS"), Flow.IN, ADAPTER, "on");
        final MessageChannel out = new MessageChannel("b", new Technology("JMS"), Flow.OUT, ADAPTER, "send");
        final ClientUse client = new ClientUse(TypeRef.of("com.example.Caller"), null, null, " ", "",
            null);
        final AdapterModel model = new AdapterModel(null, null, List.of(new InboundAdapterInfo(ADAPTER, null, null,
            null, null, null, null, null, List.of(in))), null, null, null, null, List.of(client), List.of(out), null);

        assertThat(model.channels()).containsExactly(in, out);
        assertThat(model.clients()).singleElement().satisfies(used -> {
            assertThat(used.target()).isNull();
            assertThat(used.name()).isNull();
            assertThat(used.style()).isEqualTo(ClientStyle.DECLARATIVE);
        });
        assertThat(model.withForeignKeys(List.of()).channels()).containsExactly(in, out);
    }
}
