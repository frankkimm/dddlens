package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Diagrams and report of the system with the interfaces found in the code")
class SystemInterfacesOutputTest {

    private static final TypeRef REST = TypeRef.of("com.example.order.web.OrdersController");
    private static final TypeRef WEB = TypeRef.of("com.example.order.web.PagesController");
    private static final TypeRef CLIENT = TypeRef.of("com.example.order.client.AuditClient");

    @TempDir
    private Path dir;

    private static SystemModel system() {
        final List<Operation> endpoints = List.of(new Operation("get", "Order", List.of(),
            new HttpEndpoint("GET", "/orders", "/{id}")), new Operation("page", "String", List.of(),
                new HttpEndpoint("GET", "/orders", "/view", true)));
        final ApplicationParticipant order = new ApplicationParticipant("order", null, List.of(
            new OfferedInterface("order", REST, REST, endpoints, InterfaceKind.REST),
            new OfferedInterface("order", WEB, WEB, List.of(new Operation("home", "String", List.of(),
                new HttpEndpoint("GET", "", "/", true))), InterfaceKind.WEB)),
            List.of(new UsedInterface("order", CLIENT, CLIENT, null, null, null, "AuditClient")), null, null, null,
            List.of(new MessageChannel("orders|placed", new Technology("KAFKA"), Flow.OUT, REST, "place"),
                new MessageChannel(null, new Technology("JMS"), Flow.OUT, REST, "forward")),
            new DatabaseUse(new TreeSet<>(Set.of(new Access("JPA", "JPA", 10))), List.of(TypeRef.of("com.example.order.Row"))));
        final ApplicationParticipant billing = new ApplicationParticipant("billing", null, null, null, null, null,
            null, List.of(new MessageChannel("orders|placed", new Technology("KAFKA"), Flow.IN, REST, "on")), null);
        final List<SystemParticipant> participants = List.of(order, billing,
            new ExternalParticipant(new ExternalSystem("order database", ExternalSystem.Kind.DATABASE, "JPA")),
            new ExternalParticipant(new ExternalSystem("ledger", ExternalSystem.Kind.DATABASE, "shared")),
            new ExternalParticipant(new ExternalSystem("AuditClient", ExternalSystem.Kind.PARTNER,
                "target unknown")));
        return new SystemModel(participants, List.of(new InterfaceRelation(new End("order", CLIENT),
            new End("AuditClient", null), new InterfaceRelation.Derived(List.of()))), null,
            List.of(SystemFinding.of(Category.TARGET_UNKNOWN, "order", CLIENT.qualifiedName(), "unknown target"),
                SystemFinding.of(Category.CHANNEL_UNNAMED, "order", REST.qualifiedName() + "#forward", "no name")),
            null, List.of(new ChannelRelation("order", "billing", "orders|placed", new Technology("KAFKA"))));
    }

    @Test
    @DisplayName("draws web user interfaces, databases and channels in the component diagram only")
    void shouldDrawNewElements() throws IOException {
        new SystemDiagramAdapter().write(system(), settings("en"));

        final String nomnoml = read("system-components.nomnoml");
        assertThat(nomnoml).contains("[order] - [<lollipop> PagesController (web)]",
            "[<database> order database]", "[order] -> JPA [order database]", "[<pipe> orders_placed]",
            "[order] -> [<pipe> orders_placed]", "[<pipe> orders_placed] -> [billing]",
            "[<database> database (found in the code: kind of access on the connection)]",
            "(web) — web user interface", "message channel: sender -> channel -> receiver");
        final String plantUml = read("system-components.puml");
        assertThat(plantUml).contains("database \"order database\" as", "queue \"orders|placed\" as q1",
            "interface \"PagesController (web)\"", " : JPA");
        final String map = read("system-context-map.nomnoml");
        assertThat(map).doesNotContain("order database").contains("[<database> ledger]");
        assertThat(read("system-context-map.puml")).doesNotContain("order database")
            .contains("<<database>>");
    }

    @Test
    @DisplayName("draws a channel as its contract channel, with external receivers, queues and the distribution")
    void shouldDrawContractChannels() throws IOException {
        final de.kimmlingen.dddlens.domain.api.ApiSpecification events =
            new de.kimmlingen.dddlens.domain.api.ApiSpecification("Shop events", "events.yaml", null, List.of(
                new de.kimmlingen.dddlens.domain.api.ContractChannel("orderEvents",
                    de.kimmlingen.dddlens.domain.api.AddressTemplate.of("shop.events"), "Order events", null,
                    List.of())), List.of());
        final de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology jms =
            de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology.ofLabel("jms");
        final de.kimmlingen.dddlens.domain.adapter.MessageChannel sent =
            new de.kimmlingen.dddlens.domain.adapter.MessageChannel("shop.events", jms,
                de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow.OUT,
                de.kimmlingen.dddlens.domain.model.TypeRef.of("com.example.Sender"), "send")
                .withDestination(de.kimmlingen.dddlens.domain.adapter.Destination.of(null,
                    de.kimmlingen.dddlens.domain.adapter.Destination.Distribution.PUBLISH_SUBSCRIBE));
        final de.kimmlingen.dddlens.domain.system.ExternalSystem audit =
            new de.kimmlingen.dddlens.domain.system.ExternalSystem("audit",
                de.kimmlingen.dddlens.domain.system.ExternalSystem.Kind.PARTNER, null);
        final de.kimmlingen.dddlens.domain.usecase.EntryPoint place = useCase("PlaceOrder");
        final de.kimmlingen.dddlens.domain.usecase.EntryPoint dispatch = useCase("DispatchEvents");
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("shop", null, null, null,
            null, null, null, List.of(sent), null).withHandoverPaths(List.of(
                new de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.HandoverPath("shop.events", dispatch,
                    List.of(new de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Handover("outbox", place,
                        dispatch)), List.of(place)))),
            new de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant(audit)), null, null, null,
            null, List.of(new de.kimmlingen.dddlens.domain.system.ChannelRelation("shop", "audit", "orderEvents", jms,
                "Shop events#orderEvents", "audit-queue",
                de.kimmlingen.dddlens.domain.system.ChannelRelation.Basis.WORKSPACE)), null,
            new de.kimmlingen.dddlens.domain.system.SystemContracts(java.util.Map.of("shop", List.of(events)),
                List.of(new de.kimmlingen.dddlens.domain.system.ChannelAssignment("shop", "shop.events",
                    "Shop events", "orderEvents", de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis.ADDRESS)),
                null));

        new SystemDiagramAdapter().write(system, settings("en"));

        assertThat(read("system-components.nomnoml")).contains("[<pipe> Order events]",
            "[shop] -> [<pipe> Order events]", "[<pipe> Order events] -> audit-queue [audit]",
            "Order events: publish-subscribe");
        assertThat(read("system-components.puml")).contains("queue \"Order events\" as q1", " : audit-queue");
        assertThat(read("contract-channel-shop-events-orderevents.nomnoml")).contains("[<pipe> Order events]",
            "[<note> Address: shop.events] -- [<pipe> Order events]",
            "[<participant> shop|Sender] publish-subscribe -> [<pipe> Order events]",
            "[<pipe> Order events] -> audit-queue [<participant> audit]",
            "[<usecase> PlaceOrder] outbox -> [<usecase> DispatchEvents]",
            "[<usecase> DispatchEvents] -> [<participant> shop|Sender]");
        assertThat(read("contract-channel-shop-events-orderevents.puml")).contains("queue \"Order events\" as channel",
            "component \"shop\\nSender\" as p1", "component \"audit\" as p2", "p1 --> channel : publish-subscribe",
            "channel --> p2 : audit-queue",
            "usecase \"PlaceOrder\" as u1", "u1 --> u2 : outbox", "u2 --> p1");
        assertThat(read("contract-channel-shop-events-orderevents.html")).contains("Contract channel – Order events");
    }

    @Test
    @DisplayName("lists endpoints, channels, databases and open cases in the report")
    void shouldReportNewElements() throws IOException {
        final String report = Files.readString(new SystemReportAdapter().write(system(), settings("de")),
            StandardCharsets.UTF_8);

        assertThat(report).contains("Angebotene HTTP-Schnittstellen", "GET /orders/{id}", "GET /orders/view (web)",
            "Nachrichtenkanäle", "orders|placed", "(ohne Namen)", "sendet", "empfängt", "Datenbanken",
            "order database", "JPA", "Offen", "unknown target", "no name");
    }

    @Test
    @DisplayName("leaves the new sections out of a system without them")
    void shouldLeaveOutNewSections() throws IOException {
        final String report = Files.readString(new SystemReportAdapter().write(new SystemModel(List.of(
            new ApplicationParticipant("order", null, null, null)), null, null, null), settings("en")),
            StandardCharsets.UTF_8);

        assertThat(report).doesNotContain("Offered HTTP interfaces", "Message channels", "Databases", ">Open<",
            "Contracts");
    }

    @Test
    @DisplayName("lists the contract channels with messages, operations and the channels assigned to them")
    void shouldReportContracts() throws IOException {
        final de.kimmlingen.dddlens.domain.api.ApiSpecification events =
            new de.kimmlingen.dddlens.domain.api.ApiSpecification("Shop events", "events.yaml", null, List.of(
                new de.kimmlingen.dddlens.domain.api.ContractChannel("orderEvents",
                    de.kimmlingen.dddlens.domain.api.AddressTemplate.of("shop.{region}.orders"), null, null,
                    List.of(new de.kimmlingen.dddlens.domain.api.ContractMessage("OrderPlaced", null,
                        "OrderPlacedPayload", null)))),
                List.of(new de.kimmlingen.dddlens.domain.api.MessageOperation("publish",
                    de.kimmlingen.dddlens.domain.api.MessageOperation.Direction.SEND, "orderEvents", null)));
        final de.kimmlingen.dddlens.domain.adapter.MessageChannel sent =
            new de.kimmlingen.dddlens.domain.adapter.MessageChannel("shop.eu.orders",
                de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology.ofLabel("jms"),
                de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow.OUT,
                de.kimmlingen.dddlens.domain.model.TypeRef.of("com.example.Sender"), "send");
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("shop", null, null, null,
            null, null, null, List.of(sent), null)), null, null, null, null, null, null,
            new de.kimmlingen.dddlens.domain.system.SystemContracts(java.util.Map.of("shop", List.of(events)),
                List.of(new de.kimmlingen.dddlens.domain.system.ChannelAssignment("shop", "shop.eu.orders",
                    "Shop events", "orderEvents", de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis.ADDRESS)),
                null));

        final String report = Files.readString(new SystemReportAdapter().write(system, settings("de")),
            StandardCharsets.UTF_8);

        assertThat(report).contains("Verträge", "Vertragskanal", "orderEvents (Adresse)", "shop.{region}.orders",
            "OrderPlaced (OrderPlacedPayload)", "publish: sendet", "shop: shop.eu.orders (Adresse)");
    }

    private String read(final String name) throws IOException {
        return Files.readString(dir.resolve("system").resolve(name), StandardCharsets.UTF_8);
    }

    private SystemSettings settings(final String language) {
        return new SystemSettings(dir.resolve("system"), false, language, false);
    }

    private static de.kimmlingen.dddlens.domain.usecase.EntryPoint useCase(final String name) {
        return new de.kimmlingen.dddlens.domain.usecase.EntryPoint(de.kimmlingen.dddlens.domain.usecase.EntryKind.USE_CASE,
            de.kimmlingen.dddlens.domain.model.TypeRef.of("com.example.application." + name), null, null);
    }
}
