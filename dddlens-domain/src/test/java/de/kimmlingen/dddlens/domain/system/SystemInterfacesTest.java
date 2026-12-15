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
import de.kimmlingen.dddlens.domain.api.AddressTemplate;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import java.util.List;
import java.util.Map;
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

    private static final DatabaseUse JPA = new DatabaseUse(new TreeSet<>(Set.of(new Access("JPA", "JPA", 10), new Access("SPRING_DATA", "Spring Data", 20))),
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
                new MessageChannel("orders.placed", new Technology("JMS"), Flow.IN, LISTENER, "placed")))),
            null, null, null, null, null, List.of(new MessageChannel("payments.done", new Technology("JMS"), Flow.OUT,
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
            List.of(new MessageChannel("orders.placed", new Technology("JMS"), Flow.OUT, PUBLISHER, "placed"),
                new MessageChannel(null, new Technology("JMS"), Flow.OUT, PUBLISHER, "forward"),
                new MessageChannel("orders.placed", new Technology("JMS"), Flow.IN, PUBLISHER, "echo")), JPA));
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
            "orders.placed", new Technology("JMS")));
        assertThat(system.findings()).extracting(SystemFinding::category).contains(Category.CHANNEL_UNNAMED);
        assertThat(system.participants()).filteredOn(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast)
            .filteredOn(application -> application.name().equals("order")).singleElement()
            .satisfies(application -> assertThat(application.channels()).hasSize(3));
    }

    @Test
    @DisplayName("assigns the channels of all applications to the contracts and reports unused contract channels")
    void shouldAssignChannelsToContracts() {
        final ApiSpecification events =
            new ApiSpecification("Order events", "events.yaml", null, List.of(
                new ContractChannel("orderEvents",
                    AddressTemplate.of("orders.{kind}"), null, null, null),
                new ContractChannel("refunds",
                    AddressTemplate.of("refunds"), null, null, null)),
                null, List.of(de.kimmlingen.dddlens.domain.finding.Finding.of(
                    de.kimmlingen.dddlens.domain.finding.FindingCategory.REFERENCE_UNRESOLVED, null, "events.yaml",
                    "./missing.yaml", "the document cannot be read")));

        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs(), Map.of("order", List.of(events)));

        assertThat(system.contracts().assignments()).extracting(ChannelAssignment::application,
            ChannelAssignment::channel, ChannelAssignment::contractChannel, ChannelAssignment::basis).containsExactly(
                org.assertj.core.groups.Tuple.tuple("billing", "orders.placed", "orderEvents",
                    ChannelAssignment.Basis.ADDRESS),
                org.assertj.core.groups.Tuple.tuple("order", "orders.placed", "orderEvents",
                    ChannelAssignment.Basis.ADDRESS));
        assertThat(system.contracts().distinct()).containsExactly(events);
        assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject).contains(
            org.assertj.core.groups.Tuple.tuple(Category.CONTRACT_CHANNEL_UNUSED, "Order events#refunds"),
            org.assertj.core.groups.Tuple.tuple(Category.CONTRACT_PROBLEM, "events.yaml"));
        // billing lists no contract: its channel without contract is no finding
        assertThat(system.findings()).extracting(SystemFinding::category)
            .doesNotContain(Category.CHANNEL_WITHOUT_CONTRACT);
        assertThat(ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order")), inputs()).contracts())
            .isEqualTo(SystemContracts.NONE);
    }

    @Test
    @DisplayName("leaves a description of HTTP operations listed for an application to the contracts")
    void shouldLeaveDescriptionsOfOperationsToTheContracts() {
        final ApiSpecification orders =
            new ApiSpecification("Orders", "api/orders.yaml", List.of(
                new ApiOperation("Orders", "findOrder", "GET", "/orders/{id}")));
        final ApiSpecification events =
            new ApiSpecification("Order events", "events.yaml", null, List.of(
                new ContractChannel("orderEvents",
                    AddressTemplate.of("orders.{kind}"), null, null, null)), null,
                null);
        final ApiSpecification empty =
            new ApiSpecification("Empty", "empty.yaml", List.of());

        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("billing")), inputs(), Map.of("order", List.of(orders, events, empty)));

        // the operations become contracts of the system; the assembler only assigns channels
        assertThat(system.findings()).extracting(SystemFinding::subject).doesNotContain("api/orders.yaml");
        assertThat(system.contracts().distinct()).contains(orders, events);
        assertThat(Category.values()).extracting(Category::code).doesNotContain(java.util.Optional.of(
            "DDDLENS-182"));
        assertThat(Category.CONSUMED_CONTRACT_WITHOUT_CLIENT.code()).hasValue("DDDLENS-191");
    }

    @Test
    @DisplayName("assigns a channel by the type of its messages and reports messages of the contract no type carries")
    void shouldAssignByMessageTypeAndReportUnusedMessages() {
        final ApiSpecification events =
            new ApiSpecification("Order events", "events.yaml", null, List.of(
                new ContractChannel("orderEvents", null, null, null, List.of(
                    new de.kimmlingen.dddlens.domain.api.ContractMessage("OrderPlaced", null, null, null),
                    new de.kimmlingen.dddlens.domain.api.ContractMessage("OrderCancelled", null, null, null)))),
                null, null);
        final ArchitectureModel typed = model(new AdapterModel(null, null, List.of(), null, null, null, null,
            List.of(), List.of(new MessageChannel("orders.out", new Technology("JMS"), Flow.OUT, PUBLISHER, "placed")
                .withMessageTypes(List.of(TypeRef.of("com.example.generated.events.OrderPlacedDto")))), JPA));

        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order")),
            List.of(ApplicationInput.analysed("order", typed)), Map.of("order", List.of(events)));

        assertThat(system.contracts().assignments()).extracting(ChannelAssignment::channel,
            ChannelAssignment::contractChannel, ChannelAssignment::basis).containsExactly(
                org.assertj.core.groups.Tuple.tuple("orders.out", "orderEvents", ChannelAssignment.Basis.MESSAGE_TYPE));
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_MESSAGE_UNUSED)
            .extracting(SystemFinding::subject).containsExactly("Order events#orderEvents#OrderCancelled");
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
        assertThatThrownBy(() -> new ChannelRelation("order", "order", "a", new Technology("KAFKA")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ChannelRelation("a", "b", "x", new Technology("KAFKA")))
            .isLessThan(new ChannelRelation("a", "b", "y", new Technology("KAFKA")));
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
