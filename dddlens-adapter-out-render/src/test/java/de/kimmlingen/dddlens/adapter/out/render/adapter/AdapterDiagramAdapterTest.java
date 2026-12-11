package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.AdapterType.TypeField;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.SignatureType;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo.TypeMapping;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The adapter diagrams are drawn from the architecture model alone: the model of this test is built by hand, no
 * class file is read.
 */
@DisplayName("AdapterDiagramAdapter")
class AdapterDiagramAdapterTest {

    private static final String BASE = "com.example.";
    private static final TypeRef RESOURCE = TypeRef.of(BASE + "adapter.in.web.OrderResource");
    private static final TypeRef ADMIN_RESOURCE = TypeRef.of(BASE + "adapter.in.admin.OrderResource");
    private static final TypeRef API = TypeRef.of(BASE + "api.OrdersApi");
    private static final TypeRef MISSING_API = TypeRef.of(BASE + "api.Admin$AdminApi");
    private static final TypeRef USE_CASE = TypeRef.of(BASE + "application.PlaceOrderUseCase");
    private static final TypeRef COMMAND = TypeRef.of(BASE + "application.PlaceOrderCommand");
    private static final TypeRef REQUEST = TypeRef.of(BASE + "api.model.OrderRequest");
    private static final TypeRef LINE = TypeRef.of(BASE + "api.model.LineModel");
    private static final TypeRef KIND = TypeRef.of(BASE + "api.model.LineKind");
    private static final TypeRef REST_MAPPER = TypeRef.of(BASE + "adapter.in.web.OrderRestMapper");
    private static final TypeRef ADAPTER = TypeRef.of(BASE + "adapter.out.OrderAdapter");
    private static final TypeRef OTHER_ADAPTER = TypeRef.of(BASE + "adapter.out.CatalogAdapter");
    private static final TypeRef PORT = TypeRef.of(BASE + "application.OrderPort");
    private static final TypeRef CATALOG_PORT = TypeRef.of(BASE + "application.CatalogPort");
    private static final TypeRef CLIENT = TypeRef.of(BASE + "adapter.out.CatalogClient");
    private static final TypeRef ARTICLE = TypeRef.of(BASE + "adapter.out.Article");
    private static final TypeRef PRICE = TypeRef.of(BASE + "adapter.out.Price");
    private static final TypeRef REPOSITORY = TypeRef.of(BASE + "adapter.out.OrderRepository");
    private static final TypeRef ENTITY = TypeRef.of(BASE + "adapter.out.OrderEntity");
    private static final TypeRef LINE_ENTITY = TypeRef.of(BASE + "adapter.out.OrderLineEntity");
    private static final TypeRef KEY = TypeRef.of(BASE + "adapter.out.OrderKey");
    private static final TypeRef ENTITY_MAPPER = TypeRef.of(BASE + "adapter.out.OrderEntityMapper");
    private static final TypeRef ORDER = TypeRef.of(BASE + "domain.Order");

    private final AdapterDiagramAdapter adapter = new AdapterDiagramAdapter();

    @Test
    @DisplayName("draws overview and detail of the inbound adapters with interface, service, models and mappings")
    void shouldDrawInboundAdapters() {
        final Map<String, Diagram> diagrams = render("en");

        assertThat(diagrams.get("adapter-in-overview").spec().kind()).isEqualTo(DiagramKind.ADAPTER_IN_OVERVIEW);
        assertThat(diagrams.get("adapter-in-overview").nomnoml())
            .contains("[<CT> web.OrderResource <<Controller>> |")
            .contains("[<PA> admin.OrderResource <<PrimaryAdapter>>")
            .contains("[<API> OrdersApi <<Api>> |\n|\n+ OrderRequest place(OrderRequest, id: String)\n]")
            .contains("[<API> AdminApi <<Api>> ]")
            .contains("[<AS> PlaceOrderUseCase <<ApplicationService>> |\n|\n+ void execute(PlaceOrderCommand)\n]")
            .contains("[<API>OrdersApi <<Api>>]  <:-- [<CT>web.OrderResource <<Controller>>]")
            .contains("[<CT>web.OrderResource <<Controller>>]  -> [<AS>PlaceOrderUseCase <<ApplicationService>>]")
            .doesNotContain("OrderRequest <<ApiModel>>");
        assertThat(diagrams).containsKeys("adapter-in-web-OrderResource", "adapter-in-admin-OrderResource");
        assertThat(diagrams.get("adapter-in-web-OrderResource").spec().title())
            .isEqualTo("Inbound adapter web OrderResource");
        assertThat(diagrams.get("adapter-in-web-OrderResource").nomnoml())
            .contains("[<DC> PlaceOrderCommand <<DomainCommand>> |\norderId: String\n]")
            .contains("[<DC>PlaceOrderCommand <<DomainCommand>>]  --[<label> <<is processed by>>] --> "
                + "[<AS>PlaceOrderUseCase <<ApplicationService>>]")
            .contains("[<AM> OrderRequest <<ApiModel>> |\nlines: List<LineModel>\n]")
            .contains("[<CT>OrderResource <<Controller>>]  -[<label> Request] -> [<AM>OrderRequest <<ApiModel>>]")
            .contains("[<AM>OrderRequest <<ApiModel>>]  +-[<label> lines] - [<AM>LineModel <<ApiModel>>]")
            .contains("[<AM> LineKind <<ApiEnum>> |\nGOODS\nSERVICE\n]")
            .contains("[<AM>OrderRequest <<ApiModel>>]  --[<label> mapped by OrderRestMapper] --> "
                + "[<DC>PlaceOrderCommand <<DomainCommand>>]");
    }

    @Test
    @DisplayName("draws the outbound adapters by group with client, repository, persistence and foreign keys")
    void shouldDrawOutboundAdapters() {
        final Map<String, Diagram> diagrams = render("en");

        assertThat(diagrams.get("adapter-out-overview").nomnoml())
            .contains("[<AD> OrderAdapter <<Adapter>> |\n|\n+ Optional<Order> find(id: String)\n]")
            .contains("[<AD> CatalogAdapter <<Adapter>> ]")
            .contains("[<SP>OrderPort <<SecondaryPort>>]  <:-- [<AD>OrderAdapter <<Adapter>>]")
            .doesNotContain("JpaEntity");
        assertThat(diagrams).containsKeys("adapter-out-Orders", "adapter-out-other");
        final String orders = diagrams.get("adapter-out-Orders").nomnoml();
        assertThat(orders)
            .contains("[<JR> OrderRepository <<JpaRepository>> ]")
            .contains("[<JK> OrderKey <<JpaKey>> |\nnumber: long (order_number)\n]")
            .contains("[<TB> order_tags <<CollectionTable>> |\norder_id (foreign key)\ntag: String\n]")
            .contains("[<JE> OrderEntity <<JpaEntity>> |\nkey: OrderKey (key)\nstatus: String (status)\n"
                + "tags: Set<String> (order_tags)\n]")
            .contains("[<JE> OrderLineEntity <<JpaEntity>> |\nid: UUID (id, PK)\n]")
            .contains("[<JR>OrderRepository <<JpaRepository>>]  -[<label> manages] -> [<JE>OrderEntity <<JpaEntity>>]")
            .contains("[<JR>OrderRepository <<JpaRepository>>]  --[<label> uses] --> "
                + "[<JE>OrderLineEntity <<JpaEntity>>]")
            .contains("[<JE>OrderEntity <<JpaEntity>>]  +-[<label> key] - [<JK>OrderKey <<JpaKey>>]")
            .contains("[<JE>OrderLineEntity <<JpaEntity>>]  -[<label> FK order_id] -> [<JE>OrderEntity <<JpaEntity>>]")
            .contains("[<TB> customers <<Table>> ]")
            .contains("[<JE>OrderEntity <<JpaEntity>>]  -[<label> FK customer_id] -> [<TB>customers <<Table>>]")
            .contains("[<AR>Order <<AggregateRoot>>]  --[<label> mapped by OrderEntityMapper] --> "
                + "[<JE>OrderEntity <<JpaEntity>>]")
            .doesNotContain("CatalogClient");
        assertThat(diagrams.get("adapter-out-other").nomnoml())
            .contains("[<RC> CatalogClient <<RestClient>> |\n|\n+ Article find(id: String)\n]")
            .contains("[<RC>CatalogClient <<RestClient>>]  -[<label> Response] -> [<AM>Article <<ApiModel>>]")
            .contains("[<AM>Article <<ApiModel>>]  +-[<label> price] - [<AM>Price <<ApiModel>>]")
            .contains("#.RC:fill=#EEE8D5 bold");
    }

    @Test
    @DisplayName("uses the labels of the configured language")
    void shouldTranslateLabels() {
        final Map<String, Diagram> diagrams = render("de");

        assertThat(diagrams.get("adapter-out-Orders").nomnoml())
            .contains("key: OrderKey (Schlüssel)")
            .doesNotContain("[<label> manages]");
        assertThat(diagrams.get("adapter-in-overview").spec().title()).doesNotContain("Inbound");
    }

    @Test
    @DisplayName("draws empty overviews for a model without adapters and nothing for missing packages")
    void shouldHandleEmptyModel() {
        final ArchitectureModel empty = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null);

        final List<Diagram> configured = adapter.render(empty, environment("en", true));
        final List<Diagram> unconfigured = adapter.render(empty, environment("en", false));

        assertThat(configured).extracting(diagram -> diagram.spec().id())
            .containsExactly("adapter-in-overview", "adapter-out-overview", "adapter-out-Orders");
        assertThat(unconfigured).isEmpty();
    }

    @Test
    @DisplayName("draws the channels between sender and listener with message types and contract channel")
    void shouldDrawChannelsOfSenderAndListener() {
        final ArchitectureModel base = model();
        final AdapterModel adapters = base.adapters();
        final MessageChannel.Technology jms = new MessageChannel.Technology("jms");
        final MessageChannel sent = new MessageChannel("orders.placed", jms, MessageChannel.Flow.OUT, ADAPTER, "send",
            null, null, null, List.of(ORDER));
        final MessageChannel received = new MessageChannel("orders.placed", jms, MessageChannel.Flow.IN, RESOURCE,
            "on", null, null, null, List.of());
        final List<InboundAdapterInfo> inbound = adapters.inbound().stream()
            .map(info -> info.type().equals(RESOURCE) ? new InboundAdapterInfo(info.type(), info.apis(),
                info.services(), info.requestModels(), info.mappers(), info.typePath(), info.endpoints(),
                info.kind(), List.of(received)) : info).toList();
        final ArchitectureModel model = base.withAdapters(new AdapterModel(adapters.analysedTypes(),
            adapters.types(), inbound, adapters.outbound(), adapters.entities(), adapters.foreignKeys(),
            adapters.mappers(), adapters.clients(), List.of(sent), adapters.database()));
        final Map<String, Diagram> plain = new LinkedHashMap<>();
        adapter.render(model, environment("de", true))
            .forEach(diagram -> plain.put(diagram.spec().id(), diagram));
        final Map<String, Diagram> assigned = new LinkedHashMap<>();
        adapter.render(model, environment("de", true).withContractChannels(Map.of("orders.placed", "Order events")))
            .forEach(diagram -> assigned.put(diagram.spec().id(), diagram));

        assertThat(plain.get("adapter-out-Orders").nomnoml())
            .contains("[<MC> orders.placed <<Channel>> |\nOrder\n]")
            .contains("[<AD>OrderAdapter <<Adapter>>]  -[<label> sendet] -> [<MC>orders.placed <<Channel>>]")
            .doesNotContain("Vertragskanal");
        assertThat(plain.get("adapter-in-web-OrderResource").nomnoml())
            .contains("[<MC>orders.placed <<Channel>>]  -[<label> empfängt] -> [<CT>OrderResource <<Controller>>]");
        assertThat(assigned.get("adapter-out-Orders").nomnoml())
            .contains("[<MC> orders.placed <<Channel>> |\nOrder\nVertragskanal: Order events\n]");
        assertThat(assigned.get("adapter-in-web-OrderResource").nomnoml())
            .contains("[<MC> orders.placed <<Channel>> |\nVertragskanal: Order events\n]");
        assertThat(plain.get("adapter-out-overview").nomnoml()).doesNotContain("orders.placed");
    }

    private Map<String, Diagram> render(final String language) {
        final Map<String, Diagram> diagrams = new LinkedHashMap<>();
        adapter.render(model(), environment(language, true))
            .forEach(diagram -> diagrams.put(diagram.spec().id(), diagram));
        return diagrams;
    }

    private static RenderingEnvironment environment(final String language, final boolean packages) {
        final var adapters = packages
            ? new DddlensConfiguration.AdaptersConfig("api.model", "adapter.in..", null, "adapter.out..",
                "application..", null, Map.of("Orders", List.of("adapter.out.OrderAdapter")))
            : new DddlensConfiguration.AdaptersConfig(null, null, null, null, null, null, null);
        final var output = new DddlensConfiguration.OutputConfig(null, null, language, null, null, null, null,
            null);
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            adapters, null, output), new AnalysisInput(null, null), Path.of("enhanced"));
    }

    private static ArchitectureModel model() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        role(types, roles, USE_CASE, Role.APPLICATION_SERVICE, false);
        role(types, roles, COMMAND, Role.DOMAIN_COMMAND, false);
        role(types, roles, ORDER, Role.AGGREGATE_ROOT, false);
        role(types, roles, PORT, Role.SECONDARY_PORT, true);
        role(types, roles, CATALOG_PORT, Role.SECONDARY_PORT, true);
        role(types, roles, ADMIN_RESOURCE, Role.PRIMARY_ADAPTER, true);
        final Operation place = new Operation("place", "OrderRequest",
            List.of(new Parameter("request", "OrderRequest", false), new Parameter("id", "String", true)));
        final Operation execute = new Operation("execute", "void",
            List.of(new Parameter("command", "PlaceOrderCommand", false)));
        final Operation find = new Operation("find", "Article", List.of(new Parameter("id", "String", true)));
        final List<AdapterType> structures = List.of(
            type(RESOURCE, false, false, List.of(), List.of(place)),
            type(ADMIN_RESOURCE, false, false, List.of(), List.of()),
            type(API, false, false, List.of(), List.of(place, place)),
            type(USE_CASE, false, false, List.of(), List.of(execute)),
            type(COMMAND, false, false, List.of(new TypeField("orderId", "String", false, null)), List.of()),
            type(REQUEST, false, true, List.of(new TypeField("lines", "List<LineModel>", false, List.of(LINE))),
                List.of()),
            type(LINE, false, true, List.of(new TypeField("kind", "LineKind", false, List.of(KIND))), List.of()),
            new AdapterType(KIND, "LineKind", true, true, false, true, null, List.of("GOODS", "SERVICE"), null),
            type(ADAPTER, false, false, List.of(), List.of(new Operation("find", "Optional<Order>",
                List.of(new Parameter("id", "String", true))))),
            type(OTHER_ADAPTER, false, false, List.of(), List.of(find)),
            type(PORT, false, false, List.of(), List.of()),
            type(CATALOG_PORT, false, false, List.of(), List.of()),
            type(CLIENT, true, false, List.of(), List.of(find)),
            type(ARTICLE, false, false, List.of(new TypeField("price", "Price", false, List.of(PRICE))), List.of()),
            type(PRICE, false, false, List.of(new TypeField("amount", "BigDecimal", false, null)), List.of()),
            type(REPOSITORY, false, false, List.of(), List.of()),
            type(ORDER, false, false, List.of(), List.of()));
        final List<InboundAdapterInfo> inbound = List.of(
            new InboundAdapterInfo(ADMIN_RESOURCE, List.of(MISSING_API), null, null, null),
            new InboundAdapterInfo(RESOURCE, List.of(API),
                List.of(new ServiceCall(USE_CASE, List.of(new SignatureType(Direction.INPUT, COMMAND)))),
                List.of(REQUEST), List.of(REST_MAPPER)));
        final List<OutboundAdapterInfo> outbound = List.of(
            new OutboundAdapterInfo(OTHER_ADAPTER, false, List.of(CATALOG_PORT),
                List.of(new ClientUse(CLIENT, List.of(find), List.of(new ModelUse(ARTICLE, Direction.OUTPUT)))),
                null),
            new OutboundAdapterInfo(ADAPTER, true, List.of(PORT),
                List.of(new RepositoryUse(REPOSITORY, ENTITY, List.of(ENTITY, LINE_ENTITY)),
                    new MapperUse(ENTITY_MAPPER)), List.of(ENTITY)));
        final List<PersistenceEntity> entities = List.of(
            new PersistenceEntity(ENTITY, "OrderEntity", "orders", true,
                List.of(new EntityMember("key", "OrderKey", MemberKind.EMBEDDED_KEY, null),
                    new EntityMember("status", "String", MemberKind.COLUMN, "status"),
                    new EntityMember("tags", "Set<String>", MemberKind.COLLECTION, "order_tags")),
                List.of(new EmbeddedKey(KEY, "OrderKey", "key",
                        List.of(new EntityMember("number", "long", MemberKind.COLUMN, "order_number"))),
                    new CollectionTable("order_tags", "tags", "order_id", "tag", "String"))),
            new PersistenceEntity(LINE_ENTITY, "OrderLineEntity", "order_line", true,
                List.of(new EntityMember("id", "UUID", MemberKind.PRIMARY_KEY, "id")), null));
        final List<ForeignKey> foreignKeys = List.of(
            new ForeignKey("fk_line_order", "order_line", "order_id", "orders", "id"),
            new ForeignKey("fk_order_customer", "orders", "customer_id", "customers", "id"),
            new ForeignKey("fk_unrelated", "invoices", "order_id", "orders", "id"));
        final List<MapperInfo> mappers = List.of(
            new MapperInfo(REST_MAPPER, "OrderRestMapper", null, List.of(new TypeMapping(REQUEST, COMMAND))),
            new MapperInfo(ENTITY_MAPPER, "OrderEntityMapper", null, List.of(new TypeMapping(ORDER, ENTITY))));
        final AdapterModel adapters = new AdapterModel(new TreeSet<>(List.of(RESOURCE, ADMIN_RESOURCE, ADAPTER,
            OTHER_ADAPTER, REQUEST, LINE, KIND, ENTITY, LINE_ENTITY)), structures, inbound, outbound, entities,
            foreignKeys, mappers);
        return new ArchitectureModel(types, roles, null, null, null, adapters);
    }

    private static AdapterType type(final TypeRef type, final boolean client, final boolean apiModel,
            final List<TypeField> fields, final List<Operation> operations) {
        return new AdapterType(type, AdapterNodes.lastSegment(type), true, false, client, apiModel, fields, null,
            operations);
    }

    private static void role(final TreeMap<TypeRef, TypeInfo> types, final TreeMap<TypeRef, ResolvedRoles> roles,
            final TypeRef type, final Role role, final boolean hexagonal) {
        types.put(type, TypeInfo.of(type, TypeKind.CLASS));
        final ResolvedRole resolved = new ResolvedRole(new RoleAssignment(type, role, RoleDetails.none(),
            RoleSource.of(RoleSourceKind.YAML_CLASS, "test")), List.of());
        roles.put(type, hexagonal ? new ResolvedRoles(null, resolved) : new ResolvedRoles(resolved, null));
    }
}
