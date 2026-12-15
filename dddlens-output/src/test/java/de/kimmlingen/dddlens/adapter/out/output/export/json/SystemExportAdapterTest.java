package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.OperationMatch;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
import de.kimmlingen.dddlens.domain.system.MemberRef;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemColor;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemGroups;
import de.kimmlingen.dddlens.domain.system.SystemMembership;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SystemExportAdapter")
class SystemExportAdapterTest {

    private static final TypeRef API = TypeRef.of("com.example.payment.PaymentApi");
    private static final TypeRef CLIENT = TypeRef.of("com.example.order.PaymentRestClient");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.Adapter");
    private static final TypeRef MODEL = TypeRef.of("com.example.order.PaymentRequest");

    @TempDir
    private Path dir;

    @Test
    @DisplayName("exports classifications, declared bounded contexts and planned systems")
    void shouldExportClassificationAndStatus() throws IOException {
        final SystemModel system = new SystemModel(List.of(
            new ApplicationParticipant("shop", null, null, null, Classification.CORE, List.of(
                new BoundedContext("Ordering", false, null, false),
                new BoundedContext("Shared", true, Classification.GENERIC, false))),
            new ExternalParticipant(new ExternalSystem("registry", ExternalSystem.Kind.PARTNER, null,
                Classification.SUPPORTING, SystemStatus.PLANNED))), null, null, null);

        final JsonNode participants = new ObjectMapper().readTree(new SystemExportAdapter().write(system,
            settings()).toFile()).get("participants");

        assertThat(participants.get(0).toString()).isEqualTo("{\"name\":\"registry\",\"type\":\"external\","
            + "\"kind\":\"partner\",\"classification\":\"supporting\",\"status\":\"planned\"}");
        assertThat(participants.get(1).get("classification").asText()).isEqualTo("core");
        assertThat(participants.get(1).get("boundedContexts").toString()).isEqualTo("[{\"name\":\"Ordering\","
            + "\"kind\":\"REGULAR\"},{\"name\":\"Shared\",\"kind\":\"SHARED_KERNEL\",\"classification\":\"generic\"}]");
    }

    @Test
    @DisplayName("exports participants, connections, relationships and findings in a fixed order")
    void shouldExportSystem() throws IOException {
        final Path file = new SystemExportAdapter().write(system(), settings());
        final JsonNode document = new ObjectMapper().readTree(file.toFile());

        assertThat(file.getFileName().toString()).isEqualTo("system.json");
        assertThat(document.fieldNames()).toIterable().containsExactly("formatVersion", "participants",
            "interfaceRelations", "contextRelations", "findings");
        assertThat(document.get("formatVersion").asInt()).isEqualTo(1);
        final JsonNode order = document.get("participants").get(1);
        assertThat(order.get("name").asText()).isEqualTo("order");
        assertThat(order.get("clients").get(0).get("operations").get(0).toString())
            .isEqualTo("{\"name\":\"pay\",\"http\":{\"method\":\"POST\",\"path\":\"/payments\"}}");
        assertThat(order.get("clients").get(0).get("models").get(0).asText()).isEqualTo(MODEL.qualifiedName());
        assertThat(document.get("participants").get(0).toString())
            .isEqualTo("{\"name\":\"bank\",\"type\":\"external\",\"kind\":\"partner\"}");
        assertThat(document.get("participants").get(2).get("status").asText()).isEqualTo("not-analysed");
        assertThat(order.get("boundedContexts").toString())
            .isEqualTo("[{\"name\":\"order\",\"kind\":\"REGULAR\",\"implicit\":true}]");
        assertThat(document.get("interfaceRelations").get(0).get("source").get("type").asText())
            .isEqualTo("declared");
        assertThat(document.get("interfaceRelations").get(0).get("source").get("line").asInt()).isEqualTo(4);
        assertThat(document.get("interfaceRelations").get(1).get("source").get("matches").get(0)
            .get("offeredOperation").asText()).isEqualTo("pay");
        assertThat(document.get("interfaceRelations").get(1).get("to").get("interface").asText())
            .isEqualTo(API.qualifiedName());
        assertThat(document.get("contextRelations").get(1).toString()).contains("\"kind\":\"conformist\"",
            "\"kindOrigin\":\"declared\"", "\"rule\":\"acl\"");
        assertThat(document.get("contextRelations").get(0).has("kind")).isFalse();
        assertThat(document.get("findings").get(0).toString()).isEqualTo("{\"severity\":\"warning\","
            + "\"category\":\"unmatched-client\",\"participant\":\"order\",\"subject\":\"X\",\"message\":\"m\"}");
    }

    @Test
    @DisplayName("exports the contract channels, the assignment of each channel and the choices")
    void shouldExportContracts() throws IOException {
        final de.kimmlingen.dddlens.domain.api.ContractChannel orders =
            new de.kimmlingen.dddlens.domain.api.ContractChannel("orderEvents",
                de.kimmlingen.dddlens.domain.api.AddressTemplate.of("shop.{region}.orders"), "Orders", null,
                List.of(new de.kimmlingen.dddlens.domain.api.ContractMessage("OrderPlaced", null, "OrderPlaced",
                    "Header")));
        final de.kimmlingen.dddlens.domain.api.ApiSpecification events =
            new de.kimmlingen.dddlens.domain.api.ApiSpecification("Shop events", "events.yaml", null,
                List.of(orders), List.of(new de.kimmlingen.dddlens.domain.api.MessageOperation("publish",
                    de.kimmlingen.dddlens.domain.api.MessageOperation.Direction.SEND, "orderEvents", null)));
        final de.kimmlingen.dddlens.domain.adapter.MessageChannel sent =
            new de.kimmlingen.dddlens.domain.adapter.MessageChannel("shop.eu.orders",
                de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology.ofLabel("jms"),
                de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow.OUT, ADAPTER, "send");
        final de.kimmlingen.dddlens.domain.system.SystemContracts contracts =
            new de.kimmlingen.dddlens.domain.system.SystemContracts(java.util.Map.of("shop", List.of(events)),
                List.of(new de.kimmlingen.dddlens.domain.system.ChannelAssignment("shop", "shop.eu.orders",
                    "Shop events", "orderEvents", de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis.ADDRESS)),
                List.of(new de.kimmlingen.dddlens.domain.system.ChannelChoice("shop", "audit",
                    List.of("orderEvents"))));
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("shop", null, null, null,
            null, null, null, List.of(sent), null)), null, null, null, null, null, null, contracts);

        final JsonNode document = new ObjectMapper().readTree(new SystemExportAdapter().write(system, settings())
            .toFile());

        assertThat(document.fieldNames()).toIterable().containsSequence("participants", "contractChannels",
            "channelChoices");
        assertThat(document.get("participants").get(0).get("channels").get(0).toString()).contains(
            "\"specification\":\"Shop events\"", "\"contractChannel\":\"orderEvents\"", "\"basis\":\"address\"");
        assertThat(document.get("contractChannels").get(0).toString()).isEqualTo("{\"specification\":\"Shop events\","
            + "\"source\":\"events.yaml\",\"name\":\"orderEvents\",\"address\":\"shop.{region}.orders\","
            + "\"parameters\":[\"region\"],\"title\":\"Orders\",\"messages\":[{\"name\":\"OrderPlaced\","
            + "\"payloadSchema\":\"OrderPlaced\",\"headerSchema\":\"Header\"}],\"operations\":[{\"name\":\"publish\","
            + "\"direction\":\"send\"}],\"assigned\":[{\"application\":\"shop\",\"channel\":\"shop.eu.orders\","
            + "\"basis\":\"address\"}],\"drawing\":{\"senders\":[{\"participant\":\"shop\","
            + "\"adapter\":\"com.example.Adapter\"}],\"receivers\":[],\"steps\":[]}}");
        assertThat(document.get("channelChoices").toString())
            .isEqualTo("[{\"application\":\"shop\",\"channel\":\"audit\",\"candidates\":[\"orderEvents\"]}]");
    }

    @Test
    @DisplayName("exports each channel relation with its contract channel, the queue of the receiver and its basis")
    void shouldExportChannelRelations() throws IOException {
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("shop", null, null, null),
            new ApplicationParticipant("billing", null, null, null)), null, null, null, null, List.of(
                new de.kimmlingen.dddlens.domain.system.ChannelRelation("shop", "billing", "orderEvents",
                    de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology.ofLabel("jms"),
                    "Shop events#orderEvents", "billing", de.kimmlingen.dddlens.domain.system.ChannelRelation.Basis
                        .CONTRACT),
                new de.kimmlingen.dddlens.domain.system.ChannelRelation("shop", "billing", "prices",
                    de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology.ofLabel("jms"))));

        final JsonNode relations = new ObjectMapper().readTree(new SystemExportAdapter().write(system, settings())
            .toFile()).get("channelRelations");

        assertThat(relations.get(0).toString()).isEqualTo("{\"from\":\"shop\",\"to\":\"billing\",\"channel\":"
            + "\"orderEvents\",\"technology\":\"jms\",\"contractChannel\":\"Shop events#orderEvents\","
            + "\"subscription\":\"billing\",\"basis\":\"contract\"}");
        assertThat(relations.get(1).toString()).endsWith("\"technology\":\"jms\",\"basis\":\"code-name\"}");
    }

    @Test
    @DisplayName("exports per step of a process the systems it calls")
    void shouldExportTheCallsOfSteps() throws IOException {
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("orders", null, null, null)),
            null, null, null).withProcessLinks(List.of(new ProcessLink("orders", "order", null, true, null, null, null,
                null, null, List.of(new StepCall("order", "pay", "payments", true, "com.pay.PaymentsApi",
                    "com.orders.PaymentClient", false, "orders"), new StepCall("order", "ship", "carrier", false,
                        "parcels", null, true, "shipping")))));

        final JsonNode link = new ObjectMapper().readTree(new SystemExportAdapter().write(system, settings())
            .toFile()).get("processLinks").get(0);

        assertThat(link.get("stepCalls").toString()).isEqualTo("[{\"element\":\"pay\",\"participant\":\"payments\","
            + "\"kind\":\"application\",\"interface\":\"com.pay.PaymentsApi\",\"client\":\"com.orders.PaymentClient\"},"
            + "{\"element\":\"ship\",\"participant\":\"carrier\",\"kind\":\"external\",\"channel\":\"parcels\","
            + "\"caller\":\"shipping\"}]");
    }

    @Test
    @DisplayName("exports the deliveries of a process on the process map")
    void shouldExportTheDeliveriesOfProcesses() throws IOException {
        final SystemModel system = new SystemModel(List.of(new ApplicationParticipant("orders", null, null, null)),
            null, null, null).withProcessLinks(List.of(new ProcessLink("orders", "order", null, true, null, null, null,
                null, List.of(new ProcessDelivery("test", "orders-test", "orders 1.2.0", "orders", "shop")), null)));

        final JsonNode link = new ObjectMapper().readTree(new SystemExportAdapter().write(system, settings())
            .toFile()).get("processLinks").get(0);

        assertThat(link.get("deliveries").toString()).isEqualTo("[{\"environment\":\"test\","
            + "\"definition\":\"orders-test\",\"chart\":\"orders 1.2.0\",\"release\":\"orders\","
            + "\"namespace\":\"shop\"}]");
    }

    @Test
    @DisplayName("writes the same file twice and ends with a line feed")
    void shouldBeDeterministic() throws IOException {
        final String first = Files.readString(new SystemExportAdapter().write(system(), settings()),
            StandardCharsets.UTF_8);
        final String second = Files.readString(new SystemExportAdapter().write(system(), settings()),
            StandardCharsets.UTF_8);

        assertThat(second).isEqualTo(first).endsWith("}\n").doesNotContain("\r");
    }

    @Test
    @DisplayName("exportiert die Systeme der Kästen und liest sie unverändert zurück")
    void shouldExportSystemsOfTheBoxes() throws IOException {
        final SystemMembership billing = new SystemMembership("billing", "Billing", SystemMembership.Origin.CATALOG,
            SystemColor.at(0));
        final SystemMembership shop = new SystemMembership("shop", "shop", SystemMembership.Origin.WORKSPACE,
            SystemColor.at(1));
        final SystemModel plain = system();
        final SystemGroups groups = new SystemGroups(List.of(billing, shop), java.util.Map.of(
            MemberRef.application("payment"), billing, MemberRef.external("bank"), billing,
            MemberRef.frontend("web"), shop));
        final SystemModel system = new SystemModel(plain.participants(), plain.interfaceRelations(),
            plain.contextRelations(), plain.findings(), null, null, List.of(new AnalysedFrontend("web", null,
                java.util.Map.of(), null, List.of("not read")))).withGroups(groups, List.of());

        final Path file = new SystemExportAdapter().write(system, settings());
        final JsonNode document = new ObjectMapper().readTree(file.toFile());

        assertThat(document.fieldNames()).toIterable().startsWith("formatVersion", "systems", "participants");
        assertThat(document.get("systems").toString()).isEqualTo("[{\"name\":\"billing\",\"title\":\"Billing\","
            + "\"origin\":\"catalog\",\"color\":\"#0A47B5\"},{\"name\":\"shop\",\"title\":\"shop\","
            + "\"origin\":\"workspace\",\"color\":\"#853D00\"}]");
        assertThat(document.get("participants").get(0).get("system").asText()).isEqualTo("billing");
        assertThat(document.get("participants").get(1).has("system")).isFalse();
        assertThat(document.get("participants").get(2).get("system").asText()).isEqualTo("billing");
        assertThat(document.get("frontends").get(0).get("system").asText()).isEqualTo("shop");
        assertThat(new SystemExportReaderAdapter().read(Files.readString(file), "now").groups()).isEqualTo(groups);
        assertThat(new ObjectMapper().readTree(new SystemExportAdapter().write(plain, settings()).toFile())
            .has("systems")).isFalse();
    }

    private SystemSettings settings() {
        return new SystemSettings(dir.resolve("system"), false, null, false);
    }

    private static SystemModel system() {
        final Operation pay = new Operation("pay", "Receipt", List.of(), new HttpEndpoint("POST", "/payments", ""));
        return new SystemModel(
            List.of(new ApplicationParticipant("order", null, null,
                    List.of(new UsedInterface("order", CLIENT, ADAPTER, List.of(pay), List.of(MODEL)))),
                new ApplicationParticipant("payment", "build failed",
                    List.of(new OfferedInterface("payment", API, ADAPTER, List.of(pay))), null),
                new ExternalParticipant(new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null))),
            List.of(new InterfaceRelation(new End("order", CLIENT), new End("payment", API),
                    new Derived(List.of(new OperationMatch("POST", "/payments", "pay", "pay")))),
                new InterfaceRelation(new End("bank", null), new End("order", null),
                    new Declared(new SourceLocation(4, 5)))),
            List.of(new ContextRelation("order", "payment", RelationKind.CONFORMIST, Origin.DECLARED, null,
                    List.of(new KindSuggestion(RelationKind.ANTICORRUPTION_LAYER, "acl", List.of("e")))),
                new ContextRelation("bank", "order", null, Origin.NONE, null, null)),
            List.of(SystemFinding.of(SystemFinding.Category.UNMATCHED_CLIENT, "order", "X", "m")));
    }
}
