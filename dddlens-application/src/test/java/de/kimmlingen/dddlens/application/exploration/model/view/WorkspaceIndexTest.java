package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.application.model.view.DeploymentSamples;
import de.kimmlingen.dddlens.application.model.view.ViewSamples;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.application.model.view.ViewSamples.MAPPER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDERS_API;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAY;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PLACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("WorkspaceIndex")
class WorkspaceIndexTest {

    private final WorkspaceIndex index = WorkspaceIndex.of(ViewSamples.snapshot());

    @Test
    @DisplayName("knows the use cases a type takes part in and who starts a use case in another application")
    void shouldConnectTypesAndUseCases() {
        assertThat(index.useCases("order")).containsOnlyKeys(PLACE, ViewSamples.FIND);
        assertThat(index.useCases("unknown")).isEmpty();
        assertThat(index.occurrences("order", ORDER)).extracting(occurrence -> occurrence.useCase().id(),
            View.Occurrence::layer).containsExactly(tuple(PLACE, "DOMAIN"), tuple(ViewSamples.FIND, "DOMAIN"));
        assertThat(index.occurrences("order", MAPPER)).isEmpty();
        assertThat(index.startedBy("billing", PAY)).containsExactly(ElementRef.useCase("order", PLACE));
        assertThat(index.startedBy("order", PLACE)).isEmpty();
    }

    @Test
    @DisplayName("lists what reaches a target, directly and through a use case of another application")
    void shouldTellTheReach() {
        assertThat(index.reach(ElementRef.Kind.TABLE, "payments")).extracting(row -> row.application().id(),
            row -> row.useCase().id(), View.ReachRow::access, row -> row.via() == null ? null : row.via().id())
            .containsExactly(tuple("billing", PAY, "WRITE", null), tuple("order", PLACE, "WRITE", PAY));
        assertThat(index.reach(ElementRef.Kind.TABLE, "orders")).hasSize(2);
        assertThat(index.reach(ElementRef.Kind.CHANNEL, "orders.placed")).hasSize(1);
        assertThat(index.target(ElementRef.Kind.EXTERNAL, "bank")).isPresent();
        assertThat(index.target(ElementRef.Kind.TABLE, "unknown")).isEmpty();
        assertThat(WorkspaceIndex.target(new ExportedViews.Endpoint("DATABASE", "db", null, null)).kind())
            .isEqualTo(ElementRef.Kind.TABLE);
    }

    @Test
    @DisplayName("lists the offered and used interfaces with the other side and the callers")
    void shouldTellTheInterfaces() {
        assertThat(index.interfaces("order")).extracting(row -> row.ref().label(), View.InterfaceRow::offered,
            row -> row.other() == null ? null : row.other().id(), View.InterfaceRow::endpoints)
            .containsExactly(tuple("OrdersApi", true, null, 2), tuple("PaymentClient", false, "billing", 1));
        assertThat(index.callers("order", ORDERS_API)).containsExactly(
            new ElementRef(ElementRef.Kind.EXTERNAL, null, "frontend", "frontend"));
        assertThat(index.callers("order", PAYMENT_CLIENT)).isEmpty();
        assertThat(index.interfaces("billing")).isEmpty();
    }

    @Test
    @DisplayName("finds elements by name, exact and starting hits and code before targets first")
    void shouldSearch() {
        assertThat(index.search("o", 10)).isEmpty();
        assertThat(index.search(null, 10)).isEmpty();
        final List<ElementRef> hits = index.search("order", 50);
        assertThat(hits.getFirst()).isEqualTo(ElementRef.application("order"));
        assertThat(hits).contains(ElementRef.type("order", ORDER), new ElementRef(ElementRef.Kind.TABLE, null,
            "orders", "orders"));
        assertThat(index.search("Ordering", 5)).extracting(ElementRef::kind).containsExactly(ElementRef.Kind.PART);
        assertThat(index.search("order", 2)).hasSize(2);
    }

    @Test
    @DisplayName("groups the hits by kind with the role of types and counts the further types by application")
    void shouldGroupHits() {
        assertThat(index.searchGroups("o", 3)).isEmpty();
        final List<View.SearchGroup> groups = index.searchGroups("order", 2);

        assertThat(groups).extracting(View.SearchGroup::kind).containsSubsequence(ElementRef.Kind.APPLICATION,
            ElementRef.Kind.USE_CASE, ElementRef.Kind.TYPE, ElementRef.Kind.TABLE);
        final View.SearchGroup types = groups.stream().filter(group -> group.kind() == ElementRef.Kind.TYPE)
            .findFirst().orElseThrow();
        assertThat(types.hits()).hasSize(2);
        assertThat(types.hits().getFirst().ref()).isEqualTo(ElementRef.type("order", ORDER));
        assertThat(types.hits().getFirst().role()).isEqualTo("AGGREGATE_ROOT");
        assertThat(types.more()).isPositive();
        assertThat(types.moreIn()).extracting(View.SearchCount::application, View.SearchCount::count)
            .containsExactly(tuple("order", types.hits().size() + types.more()));
        assertThat(group(groups, ElementRef.Kind.APPLICATION).hits()).extracting(View.SearchHit::role,
            View.SearchHit::useCases).containsExactly(tuple(null, 2));
        assertThat(index.role("order", ORDER)).isEqualTo("AGGREGATE_ROOT");
        assertThat(index.role("order", "unknown")).isNull();
    }

    @Test
    @DisplayName("notes every kind of hit: roles of use cases and interfaces, classes of parts, use cases of targets")
    void shouldNoteEveryKindOfHit() {
        assertThat(group(index.searchGroups("place", 5), ElementRef.Kind.USE_CASE).hits())
            .extracting(View.SearchHit::role).containsExactly(index.role("order", PLACE));
        assertThat(group(index.searchGroups("OrdersApi", 5), ElementRef.Kind.INTERFACE).hits())
            .extracting(View.SearchHit::role).containsExactly(index.role("order", ORDERS_API));
        assertThat(group(index.searchGroups("Ordering", 5), ElementRef.Kind.PART).hits())
            .extracting(View.SearchHit::role, View.SearchHit::useCases).containsExactly(tuple("core", null));
        assertThat(group(index.searchGroups("Shared", 5), ElementRef.Kind.PART).hits())
            .extracting(View.SearchHit::role).containsExactly("COMMON");
        assertThat(group(index.searchGroups("orders", 5), ElementRef.Kind.TABLE).hits())
            .extracting(View.SearchHit::role, View.SearchHit::useCases).containsExactly(tuple(null, 2));
        assertThat(group(index.searchGroups("payments", 5), ElementRef.Kind.TABLE).hits())
            .extracting(View.SearchHit::useCases).containsExactly(2);
        assertThat(group(index.searchGroups("bank", 5), ElementRef.Kind.EXTERNAL).hits())
            .extracting(View.SearchHit::useCases).containsExactly(1);
    }

    @Test
    @DisplayName("finds the elements of contracts and of the system as elements of their own kind")
    void shouldFindContractsChannelsAndExternalsByTheirKind() {
        final WorkspaceIndex withContracts = WorkspaceIndex.of(withContracts());

        assertThat(group(withContracts.searchGroups("OrderPlaced", 5), ElementRef.Kind.MESSAGE).hits())
            .extracting(hit -> hit.ref().id(), hit -> hit.ref().label(), View.SearchHit::role)
            .containsExactly(tuple("orders.yaml#orders", "OrderPlaced", "Bestellungen"));
        assertThat(group(withContracts.searchGroups("publishOrder", 5), ElementRef.Kind.CONTRACT_OPERATION).hits())
            .extracting(hit -> hit.ref().id(), View.SearchHit::role)
            .containsExactly(tuple("orders.yaml#orders", "Bestellungen"));
        assertThat(withContracts.searchGroups("OrderPlaced", 5)).extracting(View.SearchGroup::kind)
            .doesNotContain(ElementRef.Kind.CONTRACT_CHANNEL);
        assertThat(group(withContracts.searchGroups("Bestellungen", 5), ElementRef.Kind.CONTRACT_CHANNEL).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("orders.yaml#orders");
        assertThat(group(withContracts.searchGroups("order-events", 5), ElementRef.Kind.CHANNEL).hits())
            .extracting(hit -> hit.ref().id(), View.SearchHit::useCases).containsExactly(tuple("order-events", 0));
        assertThat(group(withContracts.searchGroups("tax", 5), ElementRef.Kind.EXTERNAL).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("tax");
    }

    @Test
    @DisplayName("finds the relations of the system by their client and the called participant")
    void shouldFindRelations() {
        assertThat(group(index.searchGroups("PaymentClient", 5), ElementRef.Kind.RELATION).hits())
            .extracting(hit -> hit.ref().application(), hit -> hit.ref().label(), View.SearchHit::role)
            .containsExactly(tuple("order", "PaymentClient → billing", null));
        assertThat(group(index.searchGroups("frontend →", 5), ElementRef.Kind.RELATION).hits())
            .extracting(hit -> hit.ref().label(), View.SearchHit::role)
            .containsExactly(tuple("frontend → order", "OrdersApi"));
        assertThat(ElementRef.relation("order", PAYMENT_CLIENT, "billing", null).id())
            .isEqualTo("order " + PAYMENT_CLIENT + " → billing");
    }

    @Test
    @DisplayName("lists the hits of every kind of element")
    void shouldListEveryKindOfElement() {
        assertThat(WorkspaceIndex.searchOrder()).containsExactlyInAnyOrder(ElementRef.Kind.values());
    }

    @Test
    @DisplayName("finds processes, their versions, elements, messages, errors, work types and performers")
    void shouldFindProcesses() {
        final WorkspaceIndex withProcesses = WorkspaceIndex.of(withProcesses());

        assertThat(group(withProcesses.searchGroups("Shipping", 5), ElementRef.Kind.PROCESS).hits())
            .extracting(hit -> hit.ref().application(), hit -> hit.ref().id()).containsExactly(tuple("order",
                "shipping"));
        assertThat(group(withProcesses.searchGroups("Shipping", 5), ElementRef.Kind.PROCESS_VERSION).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("shipping@1");
        assertThat(group(withProcesses.searchGroups("Pick goods", 5), ElementRef.Kind.PROCESS_STEP).hits())
            .extracting(hit -> hit.ref().id(), View.SearchHit::role).containsExactly(tuple("shipping#pick",
                "service-task"));
        assertThat(group(withProcesses.searchGroups("shipping.pick", 5), ElementRef.Kind.WORK_TYPE).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("shipping#pick");
        assertThat(group(withProcesses.searchGroups("parcel.sent", 5), ElementRef.Kind.PROCESS_MESSAGE).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("shipping#sent");
        assertThat(group(withProcesses.searchGroups("NO_STOCK", 5), ElementRef.Kind.PROCESS_ERROR).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("shipping#failed");
        assertThat(group(withProcesses.searchGroups("PickWorker", 5), ElementRef.Kind.PROCESS_PERFORMER).hits())
            .extracting(hit -> hit.ref().id()).containsExactly("com.acme.order.PickWorker");
        assertThat(withProcesses.searchGroups("Note", 5)).extracting(View.SearchGroup::kind)
            .doesNotContain(ElementRef.Kind.PROCESS_STEP);
    }

    @Test
    @DisplayName("notes next to a deployed process the environments its application is delivered to")
    void shouldNoteTheEnvironmentsOfADeployedProcess() {
        final WorkspaceSnapshot deployed = ViewSamples.withDeployedProcesses();
        final WorkspaceSnapshot delivered = new WorkspaceSnapshot(deployed.workspace(), deployed.applications(),
            DeploymentSamples.snapshot().system(), deployed.stamps());

        assertThat(group(WorkspaceIndex.of(delivered).searchGroups("Shipping", 5), ElementRef.Kind.PROCESS).hits())
            .extracting(View.SearchHit::role).containsExactly("prod, test");
        assertThat(group(WorkspaceIndex.of(deployed).searchGroups("Shipping", 5), ElementRef.Kind.PROCESS).hits())
            .extracting(View.SearchHit::role).containsOnlyNulls();
        final WorkspaceSnapshot undeployed = ViewSamples.withProcesses();
        assertThat(group(WorkspaceIndex.of(new WorkspaceSnapshot(undeployed.workspace(), undeployed.applications(),
            DeploymentSamples.snapshot().system(), undeployed.stamps())).searchGroups("Shipping", 5),
            ElementRef.Kind.PROCESS).hits()).extracting(View.SearchHit::role).containsOnlyNulls();
    }

    @Test
    @DisplayName("notes next to a step the systems it calls, after the kind of its element")
    void shouldNoteTheSystemsAStepCalls() {
        final WorkspaceSnapshot base = ViewSamples.withProcesses();

        final WorkspaceIndex index = WorkspaceIndex.of(withStepCalls(base, List.of(new StepCall("shipping", "pick",
            "billing", true, "com.example.billing.api.PaymentApi", PAYMENT_CLIENT, false, "order"), new StepCall(
                "shipping", "pick", "carrier", false, "parcels", null, true, "order"))));

        assertThat(group(index.searchGroups("Pick goods", 5), ElementRef.Kind.PROCESS_STEP).hits())
            .extracting(View.SearchHit::role).containsExactly("service-task → billing (PaymentApi), carrier (parcels)");
    }

    /** The workspace with a process map whose process shipping of order calls the given systems from its steps. */
    static WorkspaceSnapshot withStepCalls(final WorkspaceSnapshot base, final List<StepCall> calls) {
        final ExportedSystem system = base.system();
        return new WorkspaceSnapshot(base.workspace(), base.applications(), new ExportedSystem(system.label(),
            system.formatVersion(), system.participants(), system.interfaceRelations(), system.contextRelations(),
            system.conceptLinks(), system.frontends(), system.channels(), system.contractChannels(),
            system.contractDetails(), system.channelLinks(), system.findings(), List.of(new ProcessLink("order",
                "shipping", "Shipping",
                true, List.of("order"), List.of(), List.of(), List.of(), null, calls)), system.deployment()),
            base.stamps());
    }

    private static WorkspaceSnapshot withProcesses() {
        return ViewSamples.withProcesses();
    }

    private static WorkspaceSnapshot withContracts() {
        final WorkspaceSnapshot base = ViewSamples.snapshot();
        final ExportedSystem system = base.system();
        final ExportedSystem extended = new ExportedSystem(system.label(), system.formatVersion(),
            system.participants(), system.interfaceRelations(), system.contextRelations(), system.conceptLinks(),
            system.frontends(), List.of(new ExportedSystem.Channel("order", "order-events", "kafka", "SEND", null,
                null, Map.of(), List.of(), null, null, null, List.of())), List.of("orders.yaml#orders"),
            List.of(new ExportedSystem.ContractChannelDetail("orders.yaml", "orders", "Bestellungen", null, null,
                List.of("OrderPlaced"), List.of("publishOrder"))), List.of(), List.of());
        return new WorkspaceSnapshot(base.workspace(), base.applications(), extended, base.stamps());
    }

    private static View.SearchGroup group(final List<View.SearchGroup> groups, final ElementRef.Kind kind) {
        return groups.stream().filter(group -> group.kind() == kind).findFirst().orElseThrow();
    }
}
