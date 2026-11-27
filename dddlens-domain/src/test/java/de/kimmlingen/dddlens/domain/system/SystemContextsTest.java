package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.context.ConceptualDependency;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment.Basis;
import de.kimmlingen.dddlens.domain.context.PartitionAssignments;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_ADAPTER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_PORT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENTS_CONTROLLER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_API;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_PORT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.TRANSFER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.api;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.application;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.client;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.model;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.outbound;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.port;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.workspace;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SystemAssembler with declared parts")
class SystemContextsTest {

    private static final SystemAssembler ASSEMBLER = new SystemAssembler(List.of());

    private static final TypeRef PAY_HANDLER = TypeRef.of("com.example.payment.application.PayHandler");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.order.domain.OrderId");
    private static final TypeRef ORDER = TypeRef.of("com.example.order.domain.Order");

    private static Partitioning partitioning(final PartitionKind kind, final Map<TypeRef, String> types,
            final ConceptualDependency... dependencies) {
        final TreeMap<TypeRef, PartitionAssignment> byType = new TreeMap<>();
        types.forEach((type, partition) -> byType.put(type, new PartitionAssignment(type, partition, Basis.CLASS,
            null)));
        final List<Partition> partitions = new TreeSet<>(types.values()).stream().map(name -> new Partition(name,
            null, false, null, null, false)).toList();
        return new Partitioning(new PartitionAssignments(kind, partitions, byType, true), null, null,
            List.of(dependencies));
    }

    private static ArchitectureModel payment(final PartitionKind kind) {
        return model(List.of(api(PAYMENT_API, op("pay", "POST", "/payments", ""))),
            List.of(new InboundAdapterInfo(PAYMENTS_CONTROLLER, List.of(PAYMENT_API), List.of(new ServiceCall(
                PAY_HANDLER, null)), null, null)),
            List.of(outbound(BANK_ADAPTER, BANK_PORT, client(BANK_CLIENT, TRANSFER,
                op("transfer", "POST", "/transfers", "")))),
            port(BANK_PORT, new MethodInfo("transfer", List.of(TRANSFER), TypeRef.of("void"), List.of())))
            .withPartitioning(partitioning(kind, Map.of(PAY_HANDLER, "Payments", BANK_PORT, "Banking")));
    }

    private static ArchitectureModel order(final PartitionKind kind, final ConceptualDependency... dependencies) {
        return SystemFixtures.order().withPartitioning(partitioning(kind, Map.of(PAYMENT_PORT, "Billing", ORDER,
            "Ordering"), dependencies));
    }

    @Test
    @DisplayName("frames applications with several bounded contexts and anchors connections at client and interface")
    void shouldAnchorConnectionsAtBoundedContexts() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("payment")), List.of(ApplicationInput.analysed("order", order(PartitionKind.BOUNDED_CONTEXT)),
                ApplicationInput.analysed("payment", payment(PartitionKind.BOUNDED_CONTEXT))));

        assertThat(system.interfaceRelations()).filteredOn(relation -> relation.from().type() != null
            && relation.from().type().equals(PAYMENT_CLIENT)).singleElement().satisfies(relation -> {
                assertThat(relation.from().context()).isEqualTo("Billing");
                assertThat(relation.to().context()).isEqualTo("Payments");
            });
        assertThat(system.participants()).filteredOn(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast).allSatisfy(participant -> {
                assertThat(participant.framed()).isTrue();
                assertThat(participant.boundedContexts()).hasSize(2);
            });
    }

    @Test
    @DisplayName("keeps areas inside their application and connections at the application")
    void shouldKeepAreasInside() {
        final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
            application("payment")), List.of(ApplicationInput.analysed("order", order(PartitionKind.AREA)),
                ApplicationInput.analysed("payment", payment(PartitionKind.AREA))));

        assertThat(system.interfaceRelations()).allSatisfy(relation -> {
            assertThat(relation.from().context()).isNull();
            assertThat(relation.to().context()).isNull();
        });
        assertThat(system.participants()).filteredOn(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast).allSatisfy(participant -> {
                assertThat(participant.framed()).isFalse();
                assertThat(participant.contextRelations()).isEmpty();
            });
    }

    @Test
    @DisplayName("derives conceptual relations per bounded context and reports owners outside the workspace")
    void shouldDeriveConceptualRelations() {
        final ExternalSystem registry = new ExternalSystem("registry", ExternalSystem.Kind.PARTNER, null, null,
            SystemStatus.PLANNED);
        final ConceptualDependency billing = new ConceptualDependency("Billing", "registry", new TreeSet<>(List.of(
            ORDER_ID)), new TreeSet<>(List.of(PAYMENT_PORT)));
        final ConceptualDependency ordering = new ConceptualDependency("Ordering", "registry", new TreeSet<>(List.of(
            ORDER_ID)), new TreeSet<>(List.of(ORDER)));
        final ConceptualDependency unknown = new ConceptualDependency("Ordering", "nowhere", new TreeSet<>(List.of(
            ORDER_ID)), new TreeSet<>(List.of(ORDER)));

        final SystemModel framed = ASSEMBLER.assemble(workspace(List.of(registry), List.of(), application("order")),
            List.of(ApplicationInput.analysed("order", order(PartitionKind.BOUNDED_CONTEXT, billing, ordering,
                unknown))));
        final SystemModel areas = ASSEMBLER.assemble(workspace(List.of(registry), List.of(), application("order")),
            List.of(ApplicationInput.analysed("order", order(PartitionKind.AREA, billing, ordering))));

        assertThat(framed.conceptualRelations()).extracting(ConceptualRelation::fromPartition)
            .containsExactlyInAnyOrder("Billing", "Ordering");
        assertThat(framed.findings()).filteredOn(finding -> finding.category()
            == Category.FOREIGN_CONCEPT_OWNER_UNKNOWN).singleElement().satisfies(finding -> assertThat(finding
                .message()).contains("nowhere"));
        assertThat(areas.conceptualRelations()).singleElement().satisfies(relation -> {
            assertThat(relation.fromPartition()).isNull();
            assertThat(relation.usedBy()).containsExactlyInAnyOrder(ORDER, PAYMENT_PORT);
        });
    }
}
