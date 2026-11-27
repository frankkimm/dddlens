package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Building the model alone yields the adapters at the edges of the application: no diagram has to be rendered to
 * learn which interfaces an application offers and uses.
 */
@DisplayName("Adapters in the architecture model")
class AdapterModelAcceptanceTest {

    @Test
    @DisplayName("contains the inbound adapter with its interface, the use cases it calls and its request model")
    void shouldContainInboundAdapters() {
        final AdapterModel adapters = Examples.buildModel("order-adapters").model().adapters();

        assertThat(adapters.inbound()).singleElement().satisfies(controller -> {
            assertThat(controller.type().simpleName()).isEqualTo("OrdersController");
            assertThat(controller.apis()).extracting(TypeRef::simpleName).containsExactly("OrdersApi");
            assertThat(controller.services()).extracting(call -> call.service().simpleName())
                .containsExactlyInAnyOrder("PlaceOrderUseCase", "FindOrderUseCase");
            assertThat(controller.requestModels()).extracting(TypeRef::simpleName)
                .containsExactly("PlaceOrderRequest");
            assertThat(controller.mappers()).extracting(TypeRef::simpleName).containsExactly("OrderRestMapper");
            assertThat(controller.services()).filteredOn(call -> call.service().simpleName()
                .equals("PlaceOrderUseCase")).singleElement()
                .satisfies(call -> assertThat(call.signature())
                    .anySatisfy(type -> {
                        assertThat(type.direction()).isEqualTo(Direction.INPUT);
                        assertThat(type.type().simpleName()).isEqualTo("PlaceOrderCommand");
                    }));
        });
        final AdapterType api = adapters.type(adapters.inbound().get(0).apis().get(0)).orElseThrow();
        assertThat(api.operations()).extracting(Operation::name).containsExactlyInAnyOrder("getOrder", "placeOrder");
        assertThat(api.operations()).filteredOn(operation -> operation.name().equals("getOrder")).singleElement()
            .satisfies(operation -> {
                assertThat(operation.returnType()).isEqualTo("OrderResponse");
                assertThat(operation.parameters()).singleElement().satisfies(parameter -> {
                    assertThat(parameter.name()).isEqualTo("id");
                    assertThat(parameter.type()).isEqualTo("String");
                    assertThat(parameter.simple()).isTrue();
                });
            });
    }

    @Test
    @DisplayName("contains the outbound adapters with ports, client, repository and mappers")
    void shouldContainOutboundAdapters() {
        final AdapterModel adapters = Examples.buildModel("order-adapters").model().adapters();

        assertThat(adapters.outbound()).extracting(adapter -> adapter.type().simpleName())
            .containsExactlyInAnyOrder("OrderPersistenceAdapter", "PaymentClientAdapter");
        assertThat(adapters.outbound()).extracting(adapter -> adapter.type().qualifiedName()).isSorted();
        final OutboundAdapterInfo persistence = outbound(adapters, "OrderPersistenceAdapter");
        assertThat(persistence.ports()).extracting(TypeRef::simpleName)
            .containsExactlyInAnyOrder("OrderRepository", "OrderQueryPort");
        assertThat(persistence.collaborators()).filteredOn(RepositoryUse.class::isInstance).singleElement()
            .satisfies(use -> {
                final RepositoryUse repository = (RepositoryUse) use;
                assertThat(repository.repository().simpleName()).isEqualTo("OrderJpaRepository");
                assertThat(repository.usedEntities()).extracting(TypeRef::simpleName)
                    .containsExactlyInAnyOrder("OrderEntity", "OrderLineEntity");
            });
        assertThat(persistence.collaborators()).filteredOn(MapperUse.class::isInstance)
            .extracting(use -> ((MapperUse) use).mapper().simpleName()).containsExactly("OrderEntityMapper");
        final OutboundAdapterInfo payment = outbound(adapters, "PaymentClientAdapter");
        assertThat(payment.ports()).extracting(TypeRef::simpleName).containsExactly("PaymentPort");
        assertThat(payment.collaborators()).filteredOn(ClientUse.class::isInstance).singleElement()
            .satisfies(use -> {
                final ClientUse client = (ClientUse) use;
                assertThat(client.client().simpleName()).isEqualTo("PaymentRestClient");
                assertThat(client.operations()).extracting(Operation::name).containsExactly("pay");
                assertThat(client.models()).extracting(model -> model.model().simpleName(), ModelUse::direction)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("PaymentRequest", Direction.INPUT),
                        org.assertj.core.groups.Tuple.tuple("PaymentResponse", Direction.OUTPUT));
                assertThat(adapters.type(client.client())).get().extracting(AdapterType::client).isEqualTo(true);
            });
    }

    @Test
    @DisplayName("contains persistence types with tables and columns, the foreign keys and the mappings")
    void shouldContainPersistenceAndMappings() {
        final AdapterModel adapters = Examples.buildModel("order-adapters").model().adapters();

        assertThat(adapters.entities()).extracting(PersistenceEntity::simpleName)
            .containsExactlyInAnyOrder("OrderEntity", "OrderLineEntity");
        final PersistenceEntity order = adapters.entities().stream()
            .filter(entity -> entity.simpleName().equals("OrderEntity")).findFirst().orElseThrow();
        assertThat(order.tableOwner()).isTrue();
        assertThat(adapters.tableOwner(order.table())).contains(order);
        assertThat(order.members()).extracting(EntityMember::kind).contains(MemberKind.PRIMARY_KEY,
            MemberKind.COLLECTION);
        assertThat(order.parts()).filteredOn(CollectionTable.class::isInstance).singleElement()
            .satisfies(part -> assertThat(((CollectionTable) part).table()).isEqualTo("order_tags"));
        assertThat(adapters.foreignKeys()).extracting(ForeignKey::baseColumns, ForeignKey::referencedTable)
            .contains(org.assertj.core.groups.Tuple.tuple("order_id", order.table()));
        assertThat(adapters.mappers()).extracting(MapperInfo::simpleName)
            .contains("OrderRestMapper", "OrderEntityMapper", "PaymentMapper");
        assertThat(adapters.mappers()).filteredOn(mapper -> mapper.simpleName().equals("OrderEntityMapper"))
            .singleElement().satisfies(mapper -> assertThat(mapper.mappings())
                .anySatisfy(mapping -> {
                    assertThat(mapping.source().simpleName()).isEqualTo("Order");
                    assertThat(mapping.target().simpleName()).isEqualTo("OrderEntity");
                }));
    }

    @Test
    @DisplayName("is built without rendering and is empty without a section adapters")
    void shouldBeEmptyWithoutAdaptersSection() {
        assertThat(Examples.buildModel("order-yaml").model().adapters().isEmpty()).isTrue();
        assertThat(Files.exists(Examples.output("adapter-model-only"))).isFalse();
    }

    @Test
    @DisplayName("names every type shown in the adapter diagrams of the example")
    void shouldCoverTheTypesOfTheDiagrams() {
        final AdapterModel adapters = Examples.buildModel("order-adapters").model().adapters();
        final List<String> known = adapters.types().stream().map(AdapterType::simpleName).toList();

        assertThat(known).contains("OrdersController", "OrdersApi", "PlaceOrderUseCase", "FindOrderUseCase",
            "PlaceOrderRequest", "LineModel", "LineKind", "OrderResponse", "PlaceOrderCommand", "FindOrderQuery",
            "OrderSummary", "OrderPersistenceAdapter", "PaymentClientAdapter", "PaymentRestClient",
            "PaymentRequest", "PaymentResponse", "Amount", "PaymentStatus", "OrderJpaRepository", "Order",
            "OrderId");
        assertThat(adapters.analysedTypes()).contains(adapters.inbound().get(0).type());
    }

    private static OutboundAdapterInfo outbound(final AdapterModel adapters, final String simpleName) {
        return adapters.outbound().stream().filter(adapter -> adapter.type().simpleName().equals(simpleName))
            .findFirst().orElseThrow();
    }
}
