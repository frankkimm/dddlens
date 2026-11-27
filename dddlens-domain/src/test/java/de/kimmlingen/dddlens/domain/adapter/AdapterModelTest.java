package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.adapter.AdapterType.TypeField;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.SignatureType;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo.TypeMapping;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.Collaborator;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AdapterModel")
class AdapterModelTest {

    private static final TypeRef RESOURCE = TypeRef.of("com.example.adapter.in.OrderResource");
    private static final TypeRef API = TypeRef.of("com.example.api.OrdersApi");
    private static final TypeRef USE_CASE = TypeRef.of("com.example.application.PlaceOrderUseCase");
    private static final TypeRef REQUEST = TypeRef.of("com.example.api.OrderRequest");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.adapter.out.OrderAdapter");
    private static final TypeRef PORT = TypeRef.of("com.example.application.OrderPort");
    private static final TypeRef CLIENT = TypeRef.of("com.example.adapter.out.CatalogClient");
    private static final TypeRef ARTICLE = TypeRef.of("com.example.adapter.out.Article");
    private static final TypeRef REPOSITORY = TypeRef.of("com.example.adapter.out.OrderRepository");
    private static final TypeRef ENTITY = TypeRef.of("com.example.adapter.out.OrderEntity");
    private static final TypeRef ARCHIVED = TypeRef.of("com.example.adapter.out.ArchivedOrderEntity");
    private static final TypeRef KEY = TypeRef.of("com.example.adapter.out.OrderKey");
    private static final TypeRef MAPPER = TypeRef.of("com.example.adapter.out.OrderMapper");
    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    @Test
    @DisplayName("is empty without adapters and treats missing parts as empty")
    void shouldBeEmptyByDefault() {
        final AdapterModel empty = AdapterModel.empty();

        assertThat(empty.isEmpty()).isTrue();
        assertThat(empty.types()).isEmpty();
        assertThat(empty.analysedTypes()).isEmpty();
        assertThat(empty.type(ORDER)).isEmpty();
        assertThat(empty.entity(ENTITY)).isEmpty();
        assertThat(empty.tableOwner("orders")).isEmpty();
        assertThat(empty.mapper(MAPPER)).isEmpty();
        assertThat(new AdapterModel(null, List.of(type(ORDER)), null, null, null, null, null).isEmpty())
            .as("type structures alone are no adapter information").isTrue();
    }

    @Test
    @DisplayName("finds type structures, persistence types, table owners and mappers")
    void shouldFindParts() {
        final AdapterModel model = model();

        assertThat(model.isEmpty()).isFalse();
        assertThat(model.type(CLIENT)).get().extracting(AdapterType::client).isEqualTo(true);
        assertThat(model.typesByRef()).containsOnlyKeys(RESOURCE, CLIENT);
        assertThat(model.entity(ENTITY)).get().extracting(PersistenceEntity::table).isEqualTo("orders");
        assertThat(model.tableOwner("orders")).get().extracting(PersistenceEntity::type).isEqualTo(ENTITY);
        assertThat(model.tableOwner("unknown")).isEmpty();
        assertThat(model.mapper(MAPPER)).get().extracting(MapperInfo::simpleName).isEqualTo("OrderMapper");
        assertThat(model.inbound()).singleElement().satisfies(adapter -> {
            assertThat(adapter.apis()).containsExactly(API);
            assertThat(adapter.services()).singleElement().extracting(ServiceCall::service).isEqualTo(USE_CASE);
            assertThat(adapter.requestModels()).containsExactly(REQUEST);
        });
        assertThat(model.outbound()).singleElement().satisfies(adapter -> {
            assertThat(adapter.ports()).containsExactly(PORT);
            assertThat(adapter.collaborators()).hasSize(3);
            assertThat(adapter.collaborators().get(0)).isInstanceOf(ClientUse.class);
        });
    }

    @Test
    @DisplayName("adds the foreign keys of the schema and keeps everything else")
    void shouldAddForeignKeys() {
        final ForeignKey key = new ForeignKey("fk_line_order", "ORDER_LINE", "order_id", "ORDERS", "id");

        final AdapterModel model = model().withForeignKeys(List.of(key));

        assertThat(model.foreignKeys()).containsExactly(key);
        assertThat(key.baseTable()).isEqualTo("order_line");
        assertThat(key.referencedTable()).isEqualTo("orders");
        assertThat(model.inbound()).isEqualTo(model().inbound());
        assertThat(model.entities()).isEqualTo(model().entities());
        assertThat(AdapterModel.empty().withForeignKeys(List.of(key)).isEmpty()).isFalse();
    }

    @Test
    @DisplayName("copies its lists, so that later changes of the caller have no effect")
    void shouldBeImmutable() {
        final List<InboundAdapterInfo> inbound = new ArrayList<>(model().inbound());
        final List<TypeRef> apis = new ArrayList<>(List.of(API));
        final AdapterModel model = new AdapterModel(new TreeSet<>(List.of(RESOURCE)), null, inbound, null, null,
            null, null);
        final InboundAdapterInfo adapter = new InboundAdapterInfo(RESOURCE, apis, null, null, null);

        inbound.clear();
        apis.clear();

        assertThat(model.inbound()).hasSize(1);
        assertThat(adapter.apis()).containsExactly(API);
        assertThat(adapter.services()).isEmpty();
        assertThatThrownBy(() -> model.inbound().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> model.analysedTypes().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("rejects a type described twice and entries without their type")
    void shouldRejectInvalidEntries() {
        assertThatThrownBy(() -> new AdapterModel(null, List.of(type(ORDER), type(ORDER)), null, null, null, null,
            null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new InboundAdapterInfo(null, null, null, null, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OutboundAdapterInfo(null, false, null, null, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PersistenceEntity(ENTITY, "OrderEntity", null, true, null, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MapperInfo(MAPPER, null, null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Operation("find", null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ForeignKey("fk", null, "a", "orders", "id"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("keeps the parts of a persistence type and the collaborators of an adapter in their order")
    void shouldKeepOrder() {
        final PersistenceEntity entity = model().entity(ENTITY).orElseThrow();
        final OutboundAdapterInfo adapter = model().outbound().get(0);

        assertThat(entity.members()).extracting(EntityMember::kind)
            .containsExactly(MemberKind.EMBEDDED_KEY, MemberKind.COLUMN, MemberKind.COLLECTION);
        assertThat(entity.parts()).hasSize(2);
        assertThat(entity.parts().get(0)).isInstanceOf(EmbeddedKey.class);
        assertThat(entity.parts().get(1)).isInstanceOf(CollectionTable.class);
        assertThat(adapter.collaborators()).extracting(collaborator -> collaborator.getClass().getSimpleName())
            .containsExactly("ClientUse", "RepositoryUse", "MapperUse");
    }

    private static AdapterModel model() {
        final Operation find = new Operation("find", "Article", List.of(new Parameter("id", "String", true)));
        final List<AdapterType> types = List.of(
            new AdapterType(RESOURCE, "OrderResource", true, false, false, false, null, null, null),
            new AdapterType(CLIENT, "CatalogClient", true, false, true, false,
                List.of(new TypeField("articles", "List<Article>", false, List.of(ARTICLE))), null, List.of(find)));
        final InboundAdapterInfo inbound = new InboundAdapterInfo(RESOURCE, List.of(API),
            List.of(new ServiceCall(USE_CASE, List.of(new SignatureType(Direction.INPUT, ORDER)))),
            List.of(REQUEST), List.of());
        final List<Collaborator> collaborators = List.of(
            new ClientUse(CLIENT, List.of(find), List.of(new ModelUse(ARTICLE, Direction.OUTPUT))),
            new RepositoryUse(REPOSITORY, ENTITY, List.of(ARCHIVED)),
            new MapperUse(MAPPER));
        final OutboundAdapterInfo outbound = new OutboundAdapterInfo(ADAPTER, false, List.of(PORT), collaborators,
            null);
        final PersistenceEntity entity = new PersistenceEntity(ENTITY, "OrderEntity", "orders", true,
            List.of(new EntityMember("key", "OrderKey", MemberKind.EMBEDDED_KEY, null),
                new EntityMember("status", "String", MemberKind.COLUMN, "status"),
                new EntityMember("tags", "Set<String>", MemberKind.COLLECTION, "order_tags")),
            List.of(new EmbeddedKey(KEY, "OrderKey", "key",
                    List.of(new EntityMember("number", "long", MemberKind.COLUMN, "order_number"))),
                new CollectionTable("order_tags", "tags", "order_id", "tag", "String")));
        final PersistenceEntity archived = new PersistenceEntity(ARCHIVED, "ArchivedOrderEntity", "orders", false,
            null, null);
        final MapperInfo mapper = new MapperInfo(MAPPER, "OrderMapper", null,
            List.of(new TypeMapping(ORDER, ENTITY)));
        return new AdapterModel(new TreeSet<>(List.of(RESOURCE, ADAPTER)), types, List.of(inbound),
            List.of(outbound), List.of(archived, entity), null, List.of(mapper));
    }

    private static AdapterType type(final TypeRef type) {
        return new AdapterType(type, type.simpleName(), true, false, false, false, null, null, null);
    }
}
