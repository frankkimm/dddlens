package de.kimmlingen.dddlens.adapter.out.output.export.json;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;
import de.kimmlingen.dddlens.domain.system.MemberRef;
import de.kimmlingen.dddlens.domain.system.SystemGroups;
import de.kimmlingen.dddlens.domain.system.SystemMembership;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExportReaderAdapterTest.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SystemExportReaderAdapter")
class SystemExportReaderAdapterTest {

    private final SystemExportReaderAdapter reader = new SystemExportReaderAdapter();

    @Test
    @DisplayName("reads participants, connections and relationships")
    void shouldReadSystemExport() {
        final ExportedSystem system = reader.read(resource("system-current.json"), "now");

        assertThat(system.participants()).extracting(Participant::name)
            .containsExactly("bank", "order-adapters", "payment", "shop-frontend");
        assertThat(system.participants()).extracting(Participant::describe)
            .contains("application, analysed");
        assertThat(system.interfaceRelations()).hasSize(3).anySatisfy(link -> {
            assertThat(link.from()).isEqualTo("order-adapters");
            assertThat(link.interfaceType()).isEqualTo("com.example.payment.api.rest.PaymentApi");
            assertThat(link.source()).isEqualTo("derived");
        });
        assertThat(system.contextRelations()).hasSize(3).anySatisfy(link -> {
            assertThat(link.downstream()).isEqualTo("payment");
            assertThat(link.kind()).isEqualTo("conformist");
            assertThat(link.kindOrigin()).isEqualTo("declared");
        });
    }

    @Test
    @DisplayName("liest die Systeme der Kästen tolerant")
    void shouldReadSystemsOfTheBoxes() {
        final ExportedSystem system = reader.read("""
            {"formatVersion": 1,
             "systems": [{"name": "billing", "title": "Billing", "origin": "catalog", "color": "#6f27a8"},
               {"name": "shop", "color": "#123456"}, {"title": "without name"}],
             "participants": [{"name": "payment", "type": "application", "status": "analysed", "system": "billing"},
               {"name": "bank", "type": "external", "kind": "partner", "system": "billing"},
               {"name": "audit", "type": "external", "kind": "partner", "system": "unknown"},
               {"name": "archive", "type": "application", "status": "analysed"}],
             "frontends": [{"name": "shop-web", "system": "shop"}]}
            """, "now");

        assertThat(system.groups().systems()).extracting(SystemMembership::system, SystemMembership::title,
            SystemMembership::origin, member -> member.color().hex()).containsExactly(
                org.assertj.core.groups.Tuple.tuple("billing", "Billing", SystemMembership.Origin.CATALOG,
                    "#6F27A8"),
                org.assertj.core.groups.Tuple.tuple("shop", "shop", SystemMembership.Origin.WORKSPACE, "#853D00"));
        assertThat(system.groups().of(MemberRef.application("payment"))).map(SystemMembership::system)
            .contains("billing");
        assertThat(system.groups().of(MemberRef.external("bank"))).isPresent();
        assertThat(system.groups().of(MemberRef.external("audit"))).isEmpty();
        assertThat(system.groups().of(MemberRef.application("archive"))).isEmpty();
        assertThat(system.groups().of(MemberRef.frontend("shop-web"))).map(SystemMembership::system)
            .contains("shop");
        assertThat(reader.read("{\"formatVersion\": 1}", "now").groups()).isEqualTo(SystemGroups.NONE);
    }

    @Test
    @DisplayName("reads the systems the steps of the processes call")
    void shouldReadTheCallsOfSteps() {
        final ExportedSystem system = reader.read("""
            {"formatVersion": 1, "processLinks": [{"application": "orders", "process": "order", "deployed": true,
              "stepCalls": [{"element": "pay", "participant": "payments", "kind": "application",
                "interface": "com.pay.PaymentsApi", "client": "com.orders.PaymentClient"},
                {"element": "ship", "participant": "carrier", "kind": "external", "channel": "parcels",
                "caller": "shipping"}]}]}
            """, "now");

        assertThat(system.processLinks()).singleElement().satisfies(link -> assertThat(link.stepCalls())
            .containsExactly(new StepCall("order", "pay", "payments", true, "com.pay.PaymentsApi",
                "com.orders.PaymentClient", false, "orders"), new StepCall("order", "ship", "carrier", false,
                    "parcels", null, true, "shipping")));
    }

    @Test
    @DisplayName("reads the deliveries of the processes on the process map")
    void shouldReadTheDeliveriesOfProcesses() {
        final ExportedSystem system = reader.read("""
            {"formatVersion": 1, "processLinks": [{"application": "orders", "process": "order", "deployed": true,
              "deliveries": [{"environment": "test", "definition": "orders-test", "chart": "orders 1.2.0",
                "release": "orders", "namespace": "shop"}]}]}
            """, "now");

        assertThat(system.processLinks()).singleElement().satisfies(link -> assertThat(link.deliveries())
            .containsExactly(new ProcessDelivery("test", "orders-test", "orders 1.2.0", "orders", "shop",
                "diagram:SYSTEM:deployment-test-orders")));
    }

    @Test
    @DisplayName("finds the differences between two versions of the overview")
    void shouldCompareTwoVersions() {
        final SystemDiff diff = new SystemDiffService().compare(reader.read(resource("system-before.json"), "a"),
            reader.read(resource("system-current.json"), "b"));

        assertThat(diff.participants()).singleElement().satisfies(change ->
            assertThat(change.name()).isEqualTo("shop-frontend"));
        assertThat(diff.addedRelations()).isOne();
        assertThat(diff.contextRelations()).hasSize(2);
    }

    @Test
    @DisplayName("reads the named channels with their contract channel or the choices, and the contract channels")
    void shouldReadChannels() {
        final ExportedSystem system = reader.read("""
            {"formatVersion": 1,
             "participants": [{"name": "shop", "type": "application", "status": "analysed", "channels": [
               {"name": "orders.out", "technology": "kafka", "direction": "out", "adapter": "com.example.Sender",
                "configKey": "orders.out", "values": {"": "orders", "prod": "orders-prod"},
                "messageTypes": ["com.example.OrderPlaced"], "specification": "Shop events",
                "contractChannel": "orderEvents", "basis": "message-type"},
               {"name": "audit", "technology": "jms", "direction": "out", "adapter": "com.example.Audit",
                "destination": {"distribution": {"": "point-to-point", "prod": "publish-subscribe"}}},
               {"name": "shop.events", "technology": "jms", "direction": "in", "adapter": "com.example.Billing",
                "destination": {"subscription": "billing", "subscriptions": ["billing-retry"]}},
               {"technology": "jms", "direction": "in", "adapter": "com.example.Unnamed"}]}],
             "contractChannels": [{"specification": "Shop events", "name": "orderEvents", "title": "Order events",
               "address": "shop.events", "messages": [{"name": "OrderPlaced", "payloadSchema": "OrderPlacedPayload"},
               {"name": "OrderCancelled", "payloadSchema": "OrderCancelled"}],
               "operations": [{"name": "publish", "direction": "send"}],
               "drawing": {"senders": [{"participant": "shop", "adapter": "com.example.Sender",
                 "details": ["point-to-point"]}], "receivers": [{"participant": "audit-be", "external": true,
                 "details": ["audit"]}], "steps": [{"application": "shop", "from": "com.example.PlaceOrder",
                 "table": "outbox", "to": "com.example.Dispatch"}, {"application": "shop",
                 "from": "com.example.Dispatch", "to": "shop"}]}},
               {"specification": "Shop events", "name": "auditTrail"}],
             "channelChoices": [{"application": "shop", "channel": "audit",
               "candidates": ["auditTrail", "orderEvents"]}],
             "channelRelations": [{"from": "shop", "to": "audit-be", "channel": "orderEvents", "technology": "jms",
               "contractChannel": "Shop events#orderEvents", "subscription": "audit", "basis": "workspace"}],
             "findings": [{"severity": "warning", "category": "channel-without-receiver", "participant": "shop",
               "subject": "audit", "message": "no receiver"}]}
            """, "now");

        assertThat(system.contractChannel("Shop events#orderEvents")).hasValueSatisfying(detail -> {
            assertThat(detail.title()).isEqualTo("Order events");
            assertThat(detail.messages()).containsExactly("OrderPlaced (OrderPlacedPayload)", "OrderCancelled");
            assertThat(detail.operations()).containsExactly("publish: send");
            assertThat(detail.drawing().messages()).containsExactly("OrderPlaced", "OrderCancelled");
            assertThat(detail.drawing().senders()).containsExactly(new ContractChannelDrawing.End("shop", false,
                "com.example.Sender", List.of("point-to-point")));
            assertThat(detail.drawing().receivers()).containsExactly(new ContractChannelDrawing.End("audit-be", true,
                null, List.of("audit")));
            assertThat(detail.drawing().steps()).containsExactly(
                new ContractChannelDrawing.Step("shop", "com.example.PlaceOrder", "outbox", "com.example.Dispatch"),
                new ContractChannelDrawing.Step("shop", "com.example.Dispatch", null, "shop"));
        });
        assertThat(system.contractChannel("Shop events#auditTrail")).hasValueSatisfying(detail -> assertThat(
            detail.drawing()).isNull());
        assertThat(system.channelLinks()).singleElement().satisfies(link -> {
            assertThat(link.subscription()).isEqualTo("audit");
            assertThat(link.basis()).isEqualTo("workspace");
        });
        assertThat(system.findings()).extracting(ExportedSystem.Finding::category)
            .containsExactly("channel-without-receiver");
        assertThat(system.channels("shop")).filteredOn(channel -> channel.name().equals("audit")).singleElement()
            .satisfies(channel -> assertThat(channel.distribution()).containsExactly("point-to-point",
                "prod: publish-subscribe"));
        assertThat(system.channels("shop")).filteredOn(channel -> channel.name().equals("shop.events"))
            .singleElement().satisfies(channel -> assertThat(channel.subscriptions()).containsExactly("billing",
                "billing-retry"));
        assertThat(system.contractChannels()).containsExactly("Shop events#auditTrail", "Shop events#orderEvents");
        assertThat(system.channels("shop")).extracting(ExportedSystem.Channel::name)
            .containsExactly("audit", "orders.out", "shop.events");
        assertThat(system.channels("shop").get(1)).satisfies(channel -> {
            assertThat(channel.values()).containsEntry("prod", "orders-prod");
            assertThat(channel.contractChannel()).isEqualTo("orderEvents");
            assertThat(channel.basis()).isEqualTo("message-type");
            assertThat(channel.candidates()).isEmpty();
        });
        assertThat(system.channels("shop").get(0).candidates()).containsExactly("auditTrail", "orderEvents");
    }

    @Test
    @DisplayName("rejects a newer format version")
    void shouldRejectNewerFormatVersion() {
        assertThatThrownBy(() -> reader.read("{\"formatVersion\": 7}", "next"))
            .isInstanceOf(DddlensException.class).hasMessageContaining("format version 7");
    }
}
