package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.DiagramContent;
import de.kimmlingen.dddlens.domain.diagram.DiagramScope;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.ClassLinks;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.RelationDerivation;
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
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Domain diagrams with aggregates built from the model")
class AggregateDiagramTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef VOID = TypeRef.of("void");
    private static final TypeRef ORDER = type("domain.Order");
    private static final TypeRef ORDER_ID = type("domain.OrderId");
    private static final TypeRef LINE = type("domain.OrderLine");
    private static final TypeRef MONEY = type("domain.Money");
    private static final TypeRef ADDRESS = type("domain.Address");
    private static final TypeRef HOME = type("domain.HomeAddress");
    private static final TypeRef INVOICE = type("domain.Invoice");
    private static final TypeRef INVOICE_ID = type("domain.InvoiceId");
    private static final TypeRef ORDERS = type("application.OrderRepository");
    private static final TypeRef PLACE = type("application.PlaceOrderUseCase");
    private static final TypeRef HANDLER = type("application.PlaceOrderHandler");
    private static final TypeRef COMMAND = type("application.FindOrderQuery");
    private static final TypeRef SUMMARY = type("application.OrderSummary");
    private static final TypeRef ITEM = type("application.SummaryItem");
    private static final TypeRef QUERIES = type("application.OrderQueryPort");
    private static final TypeRef HELPER = type("application.PlaceOrderHandler$Step");

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private static final DomainDiagramBuilder.Options OPTIONS = new DomainDiagramBuilder.Options(false, true, true,
        "");

    private static final DomainDiagramBuilder.EdgeTexts TEXTS = new DomainDiagramBuilder.EdgeTexts("<<reads from>>",
        "<<writes to>>", "<<projected from>>");

    private final DomainDiagramBuilder builder = new DomainDiagramBuilder();

    @Test
    @DisplayName("frames an aggregate with its parts, the implementations of abstract value objects and their edges")
    void shouldFrameTheAggregate() {
        final String text = aggregate(ORDER);

        assertThat(text).contains("[<AF> Order <<Aggregate>>|\n// !!! " + ORDER + " !!!\n[<AR> Order <<AggregateRoot>> |\n"
            + "id: OrderId\nlines: List<OrderLine>\ntotal: Money\naddress: Address\nparent: OrderId\n|\n"
            + "+ void addLine(OrderLine)\n]")
            .contains("[<AR>Order <<AggregateRoot>>]  +-[<label> lines 0..*] - [<E>OrderLine <<Entity>>]")
            .contains("[<VO>HomeAddress <<ValueObject>>]  --:> [<VO>Address <<ValueObject>>]")
            .as("accessors and methods of every object are left out").doesNotContain("+ OrderId id()", "toString");
    }

    @Test
    @DisplayName("merges a use case with its handler, names the handler in labels and shows commands and calls")
    void shouldShowTheFlowsIntoTheAggregate() {
        final String text = aggregate(ORDER);

        assertThat(text).contains("// !!! " + HANDLER + " !!!\n[<AS> PlaceOrderUseCase <<ApplicationService>> |\n"
            + "+ OrderId execute(FindOrderQuery)\n]")
            .contains("[<DC> FindOrderQuery <<Query>> ]")
            .contains("[<DC>FindOrderQuery <<Query>>]  --[<label> <<is processed by>> PlaceOrderHandler.execute] --> "
                + "[<AS>PlaceOrderUseCase <<ApplicationService>>]")
            .contains("[<AS>PlaceOrderUseCase <<ApplicationService>>]  -> [<R>OrderRepository <<Repository>>]")
            .contains("[<R>OrderRepository <<Repository>>]  --> [<AF> Order <<Aggregate>>]")
            .contains("[<AS>PlaceOrderUseCase <<ApplicationService>>]  --[<label> <<calls>> Order.a, Order.addLine, "
                + "Order.b, …] --> [<AF> Order <<Aggregate>>]")
            .contains("[<AS>PlaceOrderUseCase <<ApplicationService>>]  --[<label> <<calls>> PlaceOrderHandler$Step.run]"
                + " --> [<AS>PlaceOrderHandler$Step <<ApplicationService>>]")
            .contains("[<AF> Order <<Aggregate>>]  --[<label> <<id-ref>> Order.parent] --> [<AF> Order <<Aggregate>>]")
            .doesNotContain("Invoice");
    }

    @Test
    @DisplayName("shows read models with their parts, providers and data links")
    void shouldShowReadModels() {
        final String text = aggregate(ORDER, SUMMARY);

        assertThat(text).contains("[<RM>OrderSummary <<ReadModel>>]  +-[<label> items 0..*] - "
            + "[<RM>SummaryItem <<ReadModel>>]")
            .contains("[<OS>OrderQueryPort <<OutboundService>>]  --[<label> <<provides>> OrderQueryPort.summaries] --> "
                + "[<RM>OrderSummary <<ReadModel>>]")
            .contains("[<OS>OrderQueryPort <<OutboundService>>]  --[<label> <<reads from>>] --> [<AF> Order "
                + "<<Aggregate>>]");
    }

    @Test
    @DisplayName("draws references by identity between aggregates in the overview")
    void shouldDrawReferencesInTheOverview() {
        final ArchitectureModel model = model();
        final String text = new NomnomlWriter().write(builder.domain(model, new DiagramContent().forOverview(model),
            OPTIONS, TEXTS));

        assertThat(text).contains("[<AF> Invoice <<Aggregate>>]  --[<label> <<id-ref>> Invoice.order] --> "
            + "[<AF> Order <<Aggregate>>]");
    }

    @Test
    @DisplayName("leaves out fields and methods when switched off and keeps the order of its input")
    void shouldApplyDisplayOptionsDeterministically() {
        final ArchitectureModel model = model();
        final DiagramScope scope = new DiagramContent().forAggregate(model, ORDER, List.of(), List.of());
        final String bare = new NomnomlWriter().write(builder.domain(model, scope,
            new DomainDiagramBuilder.Options(false, false, false, ""), TEXTS));

        assertThat(bare).contains("[<AR> Order <<AggregateRoot>> ]", "[<AS> PlaceOrderUseCase <<ApplicationService>> ]");
        assertThat(aggregate(ORDER)).isEqualTo(aggregate(ORDER));
    }

    private String aggregate(final TypeRef root, final TypeRef... flowsTo) {
        final ArchitectureModel model = model();
        return new NomnomlWriter().write(builder.domain(model, new DiagramContent().forAggregate(model, root,
            List.of(flowsTo), List.of()), OPTIONS, TEXTS));
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, new TypeInfo(ORDER, TypeKind.CLASS, null, null, List.of(field("id", ORDER_ID),
            new FieldInfo("lines", LINE, Cardinality.MANY, "java.util.List<" + LINE + ">"), field("total", MONEY),
            field("address", ADDRESS), new FieldInfo("parent", ORDER_ID, Cardinality.OPTIONAL)), List.of(
                method("id", List.of(), ORDER_ID), method("addLine", List.of(LINE), VOID),
                method("toString", List.of(), TypeRef.of("java.lang.String"))), null, null));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS).withFields(List.of(field("price", MONEY))));
        types.put(MONEY, TypeInfo.of(MONEY, TypeKind.RECORD));
        types.put(ADDRESS, TypeInfo.of(ADDRESS, TypeKind.ABSTRACT_CLASS));
        types.put(HOME, TypeInfo.of(HOME, TypeKind.CLASS, ADDRESS));
        types.put(INVOICE, TypeInfo.of(INVOICE, TypeKind.CLASS).withFields(List.of(field("invoiceId", INVOICE_ID),
            field("order", ORDER_ID))));
        types.put(INVOICE_ID, TypeInfo.of(INVOICE_ID, TypeKind.RECORD));
        types.put(ORDERS, service(ORDERS, TypeKind.INTERFACE, null, List.of(), method("save", List.of(ORDER), VOID)));
        types.put(PLACE, service(PLACE, TypeKind.INTERFACE, null, List.of(),
            method("execute", List.of(COMMAND), ORDER_ID)));
        types.put(HANDLER, service(HANDLER, TypeKind.CLASS, PLACE, List.of(field("orders", ORDERS)),
            method("execute", List.of(COMMAND), ORDER_ID, new CallSite(ORDERS, "save"), new CallSite(ORDER, "addLine"),
                new CallSite(ORDER, "a"), new CallSite(ORDER, "b"), new CallSite(ORDER, "c"),
                new CallSite(HELPER, "run"), new CallSite(COMMAND, "id"))));
        types.put(HELPER, service(HELPER, TypeKind.CLASS, null, List.of(), method("run", List.of(), VOID)));
        types.put(COMMAND, TypeInfo.of(COMMAND, TypeKind.RECORD));
        types.put(SUMMARY, TypeInfo.of(SUMMARY, TypeKind.RECORD).withFields(List.of(
            new FieldInfo("items", ITEM, Cardinality.MANY))));
        types.put(ITEM, TypeInfo.of(ITEM, TypeKind.RECORD));
        types.put(QUERIES, service(QUERIES, TypeKind.INTERFACE, null, List.of(), new MethodInfo("summaries", List.of(),
            TypeRef.of("java.util.List"), List.of(), "java.util.List<" + SUMMARY + ">", true)));

        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("id")));
        roles.put(ORDER_ID, ddd(ORDER_ID, Role.IDENTITY, null));
        roles.put(LINE, ddd(LINE, Role.ENTITY, null));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT, null));
        roles.put(ADDRESS, ddd(ADDRESS, Role.VALUE_OBJECT, null));
        roles.put(HOME, ddd(HOME, Role.VALUE_OBJECT, null));
        roles.put(INVOICE, ddd(INVOICE, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("invoiceId")));
        roles.put(INVOICE_ID, ddd(INVOICE_ID, Role.IDENTITY, null));
        roles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, RoleDetails.none().withAggregate(ORDER)));
        roles.put(PLACE, ddd(PLACE, Role.APPLICATION_SERVICE, null));
        roles.put(HANDLER, ddd(HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(HELPER, ddd(HELPER, Role.APPLICATION_SERVICE, null));
        roles.put(COMMAND, ddd(COMMAND, Role.DOMAIN_COMMAND, new RoleDetails(null, null, null, null, null, true, null,
            null, null, null)));
        roles.put(SUMMARY, ddd(SUMMARY, Role.READ_MODEL, null));
        roles.put(ITEM, ddd(ITEM, Role.READ_MODEL, null));
        roles.put(QUERIES, ddd(QUERIES, Role.OUTBOUND_SERVICE, new RoleDetails(null, null, null, null, null, false,
            null, new TreeSet<>(Set.of(ORDER)), null, null)));
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, null);
        return new ArchitectureModel(types, roles, new RelationDerivation().derive(model, ClassLinks.none()), null,
            null);
    }

    private static TypeRef type(final String name) {
        return TypeRef.of(BASE + name);
    }

    private static FieldInfo field(final String name, final TypeRef type) {
        return new FieldInfo(name, type, Cardinality.ONE);
    }

    private static MethodInfo method(final String name, final List<TypeRef> parameters, final TypeRef returned,
            final CallSite... calls) {
        return new MethodInfo(name, parameters, returned, List.of(calls));
    }

    private static TypeInfo service(final TypeRef type, final TypeKind kind, final TypeRef supertype,
            final List<FieldInfo> fields, final MethodInfo... methods) {
        return new TypeInfo(type, kind, supertype == null ? null : new TreeSet<>(Set.of(supertype)), null, fields,
            List.of(methods), null, null);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role,
            details == null ? RoleDetails.none() : details, SOURCE), null), null);
    }
}
