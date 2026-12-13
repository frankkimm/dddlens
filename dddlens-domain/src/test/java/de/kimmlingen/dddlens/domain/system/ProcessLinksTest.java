package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessAssembly;
import de.kimmlingen.dddlens.domain.process.ProcessBinding;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.PerformerReach;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import de.kimmlingen.dddlens.domain.process.Work;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Process map of a system")
class ProcessLinksTest {

    private static final TypeRef WORKER = TypeRef.of("com.pay.PaymentWorker");
    private static final TypeRef CLIENT = TypeRef.of("com.pay.BankClient");
    private static final TypeRef PORT = TypeRef.of("com.pay.BankPort");

    private static ProcessModel model(final String application, final Process process,
            final List<ProcessMessage> messages) {
        return new ProcessModel(new ProcessModel.Origin(application, null), process.id() + ".bpmn", List.of(process),
            List.of(), List.of(), messages, List.of(), true, List.of(), "");
    }

    private static ProcessCode code(final List<Performer> performers, final List<ProcessCodeUse> uses) {
        return new ProcessCode(performers, List.of(), uses, List.of());
    }

    private static ArchitectureModel architecture(final SortedRelations relations, final ProcessFacts facts) {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        relations.list().forEach(relation -> List.of(relation.from(), relation.to()).forEach(type -> types.put(type,
            TypeInfo.of(type, TypeKind.CLASS))));
        return new ArchitectureModel(types, new TreeMap<>(), relations.set(), null, new Scope(List.of(),
            List.of(), Set.of())).withProcesses(facts);
    }

    private record SortedRelations(List<Relation> list) {

        TreeSet<Relation> set() {
            return new TreeSet<>(list);
        }
    }

    private static Map<String, ArchitectureModel> workspace() {
        final Process order = new Process("order", "Order", true, List.of(
            ProcessElement.of("pay", "Pay", ElementKind.SERVICE_TASK).withWork(new Work("payment.collect", false,
                null, List.of(), null)),
            ProcessElement.of("ship", "Ship", ElementKind.CALL_ACTIVITY).withDetails("shipping", null, List.of(), List.of()),
            ProcessElement.of("lost", "Lost", ElementKind.CALL_ACTIVITY).withDetails("archive", null, List.of(), List.of()),
            new ProcessElement("done", "Done", ElementKind.END_EVENT, EventDefinition.MESSAGE, null, null, null, null,
                null, null, "Message_done", null, null, null)), List.of());
        final Process shipping = new Process("shipping", "Shipping", true, List.of(
            new ProcessElement("wait", "Wait", ElementKind.INTERMEDIATE_CATCH_EVENT, EventDefinition.MESSAGE, null,
                null, null, null, null, null, "Message_done", null, null, null),
            new ProcessElement("paid", "Paid", ElementKind.INTERMEDIATE_CATCH_EVENT, EventDefinition.MESSAGE, null,
                null, null, null, null, null, "Message_paid", null, null, null)), List.of());
        final ProcessCode payments = code(List.of(new Performer(WORKER, "collect", new NamedValue("payment.collect",
            TypeSource.LITERAL, null), Performer.Kind.STEP, 4)), List.of(new ProcessCodeUse(WORKER, "collect",
                ProcessCodeUse.Kind.PUBLISHES_MESSAGE, "payment.done", TypeSource.LITERAL)));
        final ProcessFacts orders = ProcessAssembly.assemble("orders", List.of(model("orders", order, List.of(
            new ProcessMessage("Message_done", "order.done", null)))), code(List.of(), List.of()), new ArrayList<>());
        final ProcessFacts shipments = ProcessAssembly.assemble("shipping", List.of(model("shipping", shipping,
            List.of(new ProcessMessage("Message_done", "order.done", null), new ProcessMessage("Message_paid",
                "payment.done", null)))), code(List.of(), List.of()), new ArrayList<>());
        final ProcessFacts paying = ProcessAssembly.assemble("payments", List.of(), payments, new ArrayList<>());
        final List<ProcessBinding.Applied> all = List.of(new ProcessBinding.Applied("orders", orders.entries(),
            orders.code()), new ProcessBinding.Applied("shipping", shipments.entries(), shipments.code()),
            new ProcessBinding.Applied("payments", paying.entries(), paying.code()));
        final Map<String, ArchitectureModel> models = new LinkedHashMap<>();
        models.put("orders", architecture(new SortedRelations(List.of()), ProcessAssembly.rebind("orders", orders,
            all).facts()));
        models.put("shipping", architecture(new SortedRelations(List.of()), shipments));
        models.put("payments", architecture(new SortedRelations(List.of(new Relation(WORKER, PORT, RelationKind.USES,
            null, null), new Relation(CLIENT, PORT, RelationKind.IMPLEMENTS, null, null))), paying));
        models.put("failed", null);
        return models;
    }

    @Test
    @DisplayName("links performers, the applications they call, call activities and messages between processes")
    void shouldLinkTheProcesses() {
        final List<InterfaceRelation> relations = List.of(new InterfaceRelation(new InterfaceRelation.End("payments",
            CLIENT), new InterfaceRelation.End("bank", null), new InterfaceRelation.Declared(null)));

        final List<ProcessLink> links = ProcessLinks.of(workspace(), relations);

        assertThat(links).extracting(ProcessLink::application, ProcessLink::process)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("orders", "order"),
                org.assertj.core.groups.Tuple.tuple("shipping", "shipping"));
        final ProcessLink order = links.getFirst();
        assertThat(order.name()).isEqualTo("Order");
        assertThat(order.performers()).containsExactly("payments");
        assertThat(order.reached()).containsExactly("bank");
        assertThat(order.calls()).containsExactly(new ProcessLink.Call("ship", "shipping", "shipping", "shipping"),
            new ProcessLink.Call("lost", "archive", null, null));
        assertThat(order.calls().get(1).known()).isFalse();
        assertThat(order.messages()).containsExactly(
            new ProcessLink.Message("order.done", "shipping", "shipping", ProcessLink.Basis.MODEL),
            new ProcessLink.Message("payment.done", "shipping", "shipping", ProcessLink.Basis.CODE));
        assertThat(order.applications()).containsExactly("orders", "payments", "bank", "shipping");
        // the step pay calls the bank from the performer in payments
        assertThat(order.stepCalls()).containsExactly(new StepCall("order", "pay", "bank", false, null,
            CLIENT.qualifiedName(), false, "payments"));
        assertThat(links.get(1).stepCalls()).isEmpty();
        assertThat(links.get(1).messages()).isEmpty();
        assertThat(ProcessLink.Basis.CODE.label()).isEqualTo("code");
    }

    @Test
    @DisplayName("follows a port to its outbound adapter, also outside the scope, and on to the client it uses")
    void shouldReachOverTheClientOfAnAdapter() {
        final TypeRef adapter = TypeRef.of("com.pay.BankAdapter");
        final TypeRef rest = TypeRef.of("com.pay.BankRestClient");
        final Map<String, ArchitectureModel> models = workspace();
        final ArchitectureModel payments = architecture(new SortedRelations(List.of(new Relation(WORKER, PORT,
            RelationKind.USES, null, null))),
            models.get("payments").processes()).withAdapters(new AdapterModel(null, null, null, List.of(
                new OutboundAdapterInfo(adapter, false, List.of(PORT), List.of(new OutboundAdapterInfo.ClientUse(rest,
                    List.of(), List.of())), List.of())), null, null, null));
        models.put("payments", payments);
        final List<InterfaceRelation> relations = List.of(new InterfaceRelation(new InterfaceRelation.End("payments",
            rest), new InterfaceRelation.End("bank", null), new InterfaceRelation.Declared(null)));

        final ProcessLink order = ProcessLinks.of(models, relations).getFirst();
        assertThat(order.reached()).containsExactly("bank");
        assertThat(order.stepCalls()).singleElement().satisfies(call -> {
            assertThat(call.label()).isEqualTo("bank");
            assertThat(call.client()).isEqualTo(rest.qualifiedName());
            assertThat(call.caller()).isEqualTo("payments");
        });
    }

    @Test
    @DisplayName("reaches the receivers of the channels the code of a performer sends on, like those of its clients")
    void shouldReachOverChannels() {
        final TypeRef other = TypeRef.of("com.pay.AuditSender");
        final Map<String, ArchitectureModel> models = workspace();
        models.put("payments", models.get("payments").withAdapters(new AdapterModel(null, null, null, null, null,
            null, null, null, List.of(new MessageChannel("payments.booked", new MessageChannel.Technology("KAFKA"),
                MessageChannel.Flow.OUT, WORKER, "collect"), new MessageChannel("payments.audit",
                    new MessageChannel.Technology("KAFKA"), MessageChannel.Flow.OUT, other, null)), null, null)));
        final List<List<String>> asked = new ArrayList<>();

        final ProcessLink order = ProcessLinks.of(models, List.of(), (application, sent) -> {
            asked.add(sent.stream().map(MessageChannel::name).toList());
            return Set.of("ledger", "payments");
        }).getFirst();

        assertThat(order.reached()).containsExactly("ledger");
        assertThat(asked).containsOnly(List.of("payments.booked"));
        assertThat(order.stepCalls()).containsExactly(new StepCall("order", "pay", "ledger", false, "payments.booked",
            null, true, "payments"));
        assertThat(ProcessLinks.of(models, List.of(), null).getFirst().reached()).isEmpty();
        assertThat(ProcessLinks.ChannelReceivers.NONE.of("payments", List.of())).isEmpty();
        assertThat(PerformerReach.sent(models.get("payments"), PerformerReach.types(models.get("payments"), WORKER)))
            .extracting(MessageChannel::name).containsExactly("payments.booked");
        assertThat(PerformerReach.types(null, WORKER)).containsExactly(WORKER);
        assertThat(PerformerReach.sent(null, Set.of(WORKER))).isEmpty();
    }

    @Test
    @DisplayName("names per process the environments and deliveries of its application, only when deployed")
    void shouldNameTheDeliveries() {
        final Delivery.ChartSource chart = new Delivery.ChartSource("r", null, "main", "", "charts/orders", "orders",
            "1.2.0", "");
        final DeploymentModel deployment = new DeploymentModel(null, List.of(new Environment("test", null, null,
            null), new Environment("prod", null, null, null)), List.of(new Delivery("orders-test", chart, null,
                "shop-test", "test", "orders", List.of("orders"), Delivery.Rendering.RENDERED, null, null),
                new Delivery("orders-prod", chart, null, "shop", "prod", "orders", List.of("orders"),
                    Delivery.Rendering.RENDERED, null, null), new Delivery("billing-prod", chart, null, "shop",
                        "prod", "billing", List.of("billing"), Delivery.Rendering.RENDERED, null, null)), null, null,
            null, null);

        assertThat(ProcessLinks.deliveries(deployment, "orders")).containsExactly(
            new ProcessDelivery("prod", "orders-prod", "orders 1.2.0", "orders", "shop",
                "diagram:SYSTEM:deployment-prod-orders"),
            new ProcessDelivery("test", "orders-test", "orders 1.2.0", "orders", "shop-test",
                "diagram:SYSTEM:deployment-test-orders"));
        assertThat(ProcessLinks.deliveries(null, "orders")).isEmpty();
        final SystemModel system = new SystemModel(null, null, null, null).withProcessLinks(List.of(
            new ProcessLink("orders", "order", null, true, null, null, null, null),
            new ProcessLink("orders", "draft", null, false, null, null, null, null)))
            .withDeployment(deployment, null, List.of());
        assertThat(system.processLinks()).extracting(link -> link.deliveries().size()).containsExactly(0, 2);
        assertThat(system.withProcessLinks(system.processLinks()).processLinks().get(1).deliveries()).hasSize(2);
        assertThatThrownBy(() -> new ProcessDelivery(" ", null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ProcessDelivery("test", null, null, null, null).chart()).isEmpty();
    }

    @Test
    @DisplayName("gives no map without processes and rejects incomplete links")
    void shouldRejectIncompleteLinks() {
        assertThat(ProcessLinks.of(Map.of("orders", architecture(new SortedRelations(List.of()), ProcessFacts.NONE)),
            null)).isEmpty();
        assertThat(new ProcessLink("a", "p", null, false, null, null, null, null).name()).isEqualTo("p");
        assertThatThrownBy(() -> new ProcessLink(" ", "p", null, false, null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessLink.Call("e", " ", null, null)).isInstanceOf(
            IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessLink.Message("m", "a", "p", null)).isInstanceOf(
            IllegalArgumentException.class);
        assertThat(new SystemModel(null, null, null, null).withProcessLinks(List.of(new ProcessLink("b", "p", null,
            true, null, null, null, null), new ProcessLink("a", "p", null, true, null, null, null, null)))
            .processLinks()).extracting(ProcessLink::application).containsExactly("a", "b");
    }
}
