package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.application;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.workspace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("System overview with the interfaces found in the code")
class SystemInterfacesTest {

    private static final SystemAssembler ASSEMBLER = new SystemAssembler(List.of());

    private static final TypeRef CONTROLLER = TypeRef.of("com.example.billing.web.PaymentController");
    private static final TypeRef PAGES = TypeRef.of("com.example.billing.web.PagesController");
    private static final TypeRef FEIGN = TypeRef.of("com.example.order.client.BillingClient");
    private static final TypeRef ROUTING = TypeRef.of("com.example.order.client.RoutingClient");
    private static final TypeRef AUDIT = TypeRef.of("com.example.order.client.AuditClient");
    private static final TypeRef LISTENER = TypeRef.of("com.example.billing.messaging.OrderListener");
    private static final TypeRef PUBLISHER = TypeRef.of("com.example.order.messaging.Publisher");

    private static final DatabaseUse JPA = new DatabaseUse(new TreeSet<>(Set.of(Access.JPA, Access.SPRING_DATA)),
        List.of(TypeRef.of("com.example.order.OrderEntity")));

    private static Operation endpoint(final String name, final String method, final String path, final boolean page) {
        return new Operation(name, "String", List.of(), new HttpEndpoint(method, "", path, page));
    }

    private static ArchitectureModel model(final AdapterModel adapters) {
        return new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null, adapters);
    }

    private static ArchitectureModel billing() {
        return model(new AdapterModel(null, null, List.of(
            new InboundAdapterInfo(CONTROLLER, null, null, null, null, null, List.of(endpoint("pay", "POST",
                "/payments", false), endpoint("all", HttpEndpoint.ANY, "/payments/all", false)), null, null),
            new InboundAdapterInfo(PAGES, null, null, null, null, null, List.of(endpoint("form", "GET",
                "/payments/form", true)), null, null),
            new InboundAdapterInfo(LISTENER, null, null, null, null, null, null, null, List.of(
                new MessageChannel("orders.placed", Technology.JMS, Flow.IN, LISTENER, "placed")))),
            null, null, null, null, null, List.of(new MessageChannel("payments.done", Technology.JMS, Flow.OUT,
                LISTENER, "placed")), null));
    }

    private static ArchitectureModel order() {
        return model(new AdapterModel(null, null, List.of(), null, null, null, null, List.of(
            new ClientUse(FEIGN, List.of(endpoint("pay", "POST", "/payments", false), endpoint("all", "GET",
                "/payments/all", false), endpoint("form", "GET", "/payments/form", false)), null, null, "billing",
                ClientStyle.DECLARATIVE),
            new ClientUse(ROUTING, List.of(endpoint("route", "GET", "/routes", false)), null,
                "http://routing:8080/routes", "RoutingClient", ClientStyle.PROGRAMMATIC),
            new ClientUse(AUDIT, List.of(), null, null, "AuditClient", ClientStyle.PROGRAMMATIC)),
            List.of(new MessageChannel("orders.placed", Technology.JMS, Flow.OUT, PUBLISHER, "placed"),
                new MessageChannel(null, Technology.JMS, Flow.OUT, PUBLISHER, "forward"),
                new MessageChannel("orders.placed", Technology.JMS, Flow.IN, PUBLISHER, "echo")), JPA));
    }

    private static List<ApplicationInput> inputs() {
        return List.of(ApplicationInput.analysed("order", order()), ApplicationInput.analysed("billing", billing()));
    }

    @Test
    @DisplayName("offers the endpoints of the adapters with their kind")
    void shouldOfferEndpoints() {
        final List<OfferedInterface> offered = ApplicationInput.analysed("billing", billing()).offered();

        assertThat(offered).extracting(OfferedInterface::type, OfferedInterface::kind).containsExactly(
            org.assertj.core.groups.Tuple.tuple(CONTROLLER, InterfaceKind.REST),
            org.assertj.core.groups.Tuple.tuple(PAGES, InterfaceKind.WEB));
    }

    @Test
    @DisplayName("matches clients with REST endpoints, not with pages, and an endpoint without method with any")
    void shouldMatchOnlyRestEndpoints() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs());

        final InterfaceRelation call = system.interfaceRelations().stream()
            .filter(relation -> FEIGN.equals(relation.from().type())).findFirst().orElseThrow();
        assertThat(call.to()).isEqualTo(new End("billing", CONTROLLER));
        assertThat(((InterfaceRelation.Derived) call.source()).matches())
            .extracting(InterfaceRelation.OperationMatch::path).containsExactly("/payments", "/payments/all");
        assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject)
            .contains(org.assertj.core.groups.Tuple.tuple(Category.UNMATCHED_OPERATION,
                "BillingClient.form GET /payments/form"));
    }

    @Test
    @DisplayName("shows clients without match as partner systems named after their target or name")
    void shouldShowPartnerSystems() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs());

        assertThat(system.participants()).filteredOn(ExternalParticipant.class::isInstance)
            .extracting(SystemParticipant::name).containsExactly("AuditClient", "http://routing:8080",
                "order database");
        assertThat(system.interfaceRelations()).extracting(relation -> relation.to().participant())
            .contains("AuditClient", "http://routing:8080");
        assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject).contains(
            org.assertj.core.groups.Tuple.tuple(Category.TARGET_UNKNOWN, AUDIT.qualifiedName()));
    }

    @Test
    @DisplayName("connects senders and receivers of a named channel and reports a channel without name")
    void shouldConnectChannels() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs());

        assertThat(system.channelRelations()).containsExactly(new ChannelRelation("order", "billing",
            "orders.placed", Technology.JMS));
        assertThat(system.findings()).extracting(SystemFinding::category).contains(Category.CHANNEL_UNNAMED);
        assertThat(system.participants()).filteredOn(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast)
            .filteredOn(application -> application.name().equals("order")).singleElement()
            .satisfies(application -> assertThat(application.channels()).hasSize(3));
    }

    @Test
    @DisplayName("leaves out a connection over a channel between applications with a declared relationship")
    void shouldPreferDeclaredRelations() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(new DeclaredRelation("order",
            "billing", FEIGN.qualifiedName(), null, null, null, null)), application("order"), application("billing")),
            inputs());

        assertThat(system.channelRelations()).isEmpty();
        assertThat(system.interfaceRelations()).filteredOn(InterfaceRelation::declared).hasSize(1);
    }

    @Test
    @DisplayName("shows the database found in the code unless the workspace declares one for the application")
    void shouldShowDatabases() {
        final SystemModel found = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs());
        assertThat(found.participants()).filteredOn(participant -> participant.name().equals("order database"))
            .singleElement().satisfies(participant -> assertThat(((ExternalParticipant) participant).system().kind())
                .isEqualTo(ExternalSystem.Kind.DATABASE));

        final ExternalSystem declared = new ExternalSystem("orders-db", ExternalSystem.Kind.DATABASE, null);
        final SystemModel withDeclaration = ASSEMBLER.assemble(workspace(List.of(declared), List.of(
            new DeclaredRelation("orders-db", "order", null, null, null, null, null)), application("order"),
            application("billing")), inputs());
        assertThat(withDeclaration.participants()).extracting(SystemParticipant::name)
            .contains("orders-db").doesNotContain("order database");
        assertThat(withDeclaration.participants()).filteredOn(ApplicationParticipant.class::isInstance)
            .map(participant -> ((ApplicationParticipant) participant).database()).containsOnlyNulls();
    }

    @Test
    @DisplayName("names a partner system after the system part of its address")
    void shouldNamePartnerSystems() {
        assertThat(UsedInterface.system("https://host:1/a/b")).isEqualTo("https://host:1");
        assertThat(UsedInterface.system("https://host")).isEqualTo("https://host");
        assertThat(UsedInterface.system("${routing.url}/routes")).isEqualTo("${routing.url}");
        assertThat(UsedInterface.system("${broken")).isEqualTo("${broken");
        assertThat(UsedInterface.system("routing")).isEqualTo("routing");
        final UsedInterface plain = new UsedInterface("order", FEIGN, FEIGN, null, null);
        assertThat(plain.ownPartner()).isFalse();
        assertThat(plain.partnerName()).isEqualTo("BillingClient");
        assertThat(new UsedInterface("order", FEIGN, FEIGN, null, null, null, "billing").partnerName())
            .isEqualTo("billing");
    }

    @Test
    @DisplayName("rejects a connection of an application over a channel with itself")
    void shouldRejectSelfConnection() {
        assertThatThrownBy(() -> new ChannelRelation("order", "order", "a", Technology.KAFKA))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ChannelRelation("a", "b", "x", Technology.KAFKA))
            .isLessThan(new ChannelRelation("a", "b", "y", Technology.KAFKA));
    }

    @Test
    @DisplayName("reports a class whose interface could not be recognised because a type was missing")
    void shouldReportUnresolvedInterfaces() {
        final TypeRef health = TypeRef.of("com.example.order.web.HealthController");
        final ArchitectureModel withGap = model(new AdapterModel(null, null, null, null, null, null, null)
            .withUnresolved(List.of(new de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface(health,
                "RestController"))));

        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order")),
            List.of(ApplicationInput.analysed("order", withGap)));

        assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject).containsExactly(
            org.assertj.core.groups.Tuple.tuple(Category.INTERFACE_UNRESOLVED, health.qualifiedName()));
        assertThatThrownBy(() -> new de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface(health, " "))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
