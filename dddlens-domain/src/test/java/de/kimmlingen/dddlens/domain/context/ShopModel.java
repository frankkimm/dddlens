package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Scope;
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

/**
 * A small shop: orders and invoices in one domain package, money in a common package, a use case per aggregate, a
 * domain service of the orders and a use case without repository.
 */
final class ShopModel {

    static final String BASE = "com.example.shop";

    static final TypeRef ORDER = type("domain.Order");
    static final TypeRef ORDER_ID = type("domain.OrderId");
    static final TypeRef LINE = type("domain.OrderLine");
    static final TypeRef INVOICE = type("domain.Invoice");
    static final TypeRef INVOICE_ID = type("domain.InvoiceId");
    static final TypeRef PLACED = type("domain.OrderPlaced");
    static final TypeRef MONEY = type("domain.common.Money");
    static final TypeRef ORDERS = type("application.OrderRepository");
    static final TypeRef INVOICES = type("application.InvoiceRepository");
    static final TypeRef PLACE = type("application.PlaceOrderUseCase");
    static final TypeRef PLACE_HANDLER = type("application.PlaceOrderHandler");
    static final TypeRef PLACE_COMMAND = type("application.PlaceOrderCommand");
    static final TypeRef INVOICING = type("application.InvoiceService");
    static final TypeRef PRICING = type("domain.PricingPolicy");
    static final TypeRef CLOCK = type("application.ClockService");
    static final TypeRef STATUS = type("domain.Status");

    private static final RoleSource YAML = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private ShopModel() {
    }

    static TypeRef type(final String name) {
        return TypeRef.of(BASE + "." + name);
    }

    static PackagePattern pattern(final String pattern) {
        return PackagePattern.relativeTo(BASE, pattern);
    }

    static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, new TypeInfo(ORDER, TypeKind.CLASS, null, null, List.of(field("orderId", ORDER_ID),
            field("lines", LINE), field("total", MONEY)), List.of(new MethodInfo("place", List.of(), PLACED,
                List.of())), null, null, null));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS).withFields(List.of(field("price", MONEY))));
        types.put(INVOICE, TypeInfo.of(INVOICE, TypeKind.CLASS).withFields(List.of(field("invoiceId", INVOICE_ID),
            field("order", ORDER_ID), field("amount", MONEY))));
        types.put(INVOICE_ID, TypeInfo.of(INVOICE_ID, TypeKind.RECORD));
        types.put(PLACED, TypeInfo.of(PLACED, TypeKind.RECORD));
        types.put(MONEY, TypeInfo.of(MONEY, TypeKind.RECORD));
        types.put(ORDERS, TypeInfo.of(ORDERS, TypeKind.INTERFACE));
        types.put(INVOICES, TypeInfo.of(INVOICES, TypeKind.INTERFACE));
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null,
            List.of(new MethodInfo("execute", List.of(PLACE_COMMAND), ORDER_ID, List.of())), null, null, null));
        types.put(PLACE_HANDLER, new TypeInfo(PLACE_HANDLER, TypeKind.CLASS, new java.util.TreeSet<>(Set.of(PLACE)),
            null, List.of(field("orders", ORDERS)), List.of(new MethodInfo("execute", List.of(PLACE_COMMAND),
                ORDER_ID, List.of(new CallSite(ORDERS, "save"), new CallSite(ORDER, "new")))), null, null, null));
        types.put(PLACE_COMMAND, TypeInfo.of(PLACE_COMMAND, TypeKind.RECORD));
        types.put(INVOICING, new TypeInfo(INVOICING, TypeKind.CLASS, null, null, List.of(field("invoices", INVOICES)),
            List.of(new MethodInfo("create", List.of(ORDER_ID), INVOICE_ID, List.of(new CallSite(INVOICES,
                "save")))), null, null, null));
        types.put(PRICING, new TypeInfo(PRICING, TypeKind.CLASS, null, null, null,
            List.of(new MethodInfo("price", List.of(ORDER), MONEY, List.of())), null, null, null));
        types.put(CLOCK, TypeInfo.of(CLOCK, TypeKind.CLASS));
        types.put(STATUS, TypeInfo.of(STATUS, TypeKind.ENUM));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, identity("orderId")));
        roles.put(ORDER_ID, ddd(ORDER_ID, Role.IDENTITY, null));
        roles.put(LINE, ddd(LINE, Role.ENTITY, null));
        roles.put(INVOICE, ddd(INVOICE, Role.AGGREGATE_ROOT, identity("invoiceId")));
        roles.put(INVOICE_ID, ddd(INVOICE_ID, Role.IDENTITY, null));
        roles.put(PLACED, ddd(PLACED, Role.DOMAIN_EVENT, null));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT, null));
        roles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, aggregate(ORDER)));
        roles.put(INVOICES, ddd(INVOICES, Role.REPOSITORY, aggregate(INVOICE)));
        roles.put(PLACE, ddd(PLACE, Role.APPLICATION_SERVICE, null));
        roles.put(PLACE_HANDLER, ddd(PLACE_HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(PLACE_COMMAND, ddd(PLACE_COMMAND, Role.DOMAIN_COMMAND, null));
        roles.put(INVOICING, ddd(INVOICING, Role.APPLICATION_SERVICE, null));
        roles.put(PRICING, ddd(PRICING, Role.DOMAIN_SERVICE, null));
        roles.put(CLOCK, ddd(CLOCK, Role.APPLICATION_SERVICE, null));
        roles.put(STATUS, ddd(STATUS, Role.VALUE_OBJECT, null));
        return new ArchitectureModel(types, roles, null, null, new Scope(List.of(pattern(BASE + "..")), List.of(), Set.of()));
    }

    static final TypeRef SALES = type("application.SalesQueryPort");
    static final TypeRef REPORT = type("application.SalesReportHandler");
    static final TypeRef EXPRESS = type("domain.ExpressLine");

    /**
     * The shop with a query port reading orders and invoices, a handler using it together with the order repository,
     * and a subtype of the order line.
     *
     * @return the extended model
     */
    static ArchitectureModel extended() {
        final ArchitectureModel model = model();
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>(model.types());
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        types.put(SALES, TypeInfo.of(SALES, TypeKind.INTERFACE));
        roles.put(SALES, ddd(SALES, Role.OUTBOUND_SERVICE, new RoleDetails(null, null, null, null, null, false, null,
            new java.util.TreeSet<>(Set.of(ORDER, INVOICE)), null, null)));
        types.put(REPORT, new TypeInfo(REPORT, TypeKind.CLASS, null, null, List.of(field("sales", SALES),
            field("orders", ORDERS)), null, null, null, null));
        roles.put(REPORT, ddd(REPORT, Role.APPLICATION_SERVICE, null));
        types.put(EXPRESS, TypeInfo.of(EXPRESS, TypeKind.CLASS, LINE));
        roles.put(EXPRESS, ddd(EXPRESS, Role.ENTITY, null));
        return new ArchitectureModel(types, roles, null, null, model.scope());
    }

    static final TypeRef SUMMARY = type("application.OrderSummary");
    static final TypeRef SUMMARIES = type("application.FindOrderSummariesUseCase");
    static final TypeRef SUMMARIES_HANDLER = type("application.SummaryReportHandler");
    static final TypeRef SUMMARIES_QUERY = type("application.FindOrderSummariesQuery");
    static final TypeRef REMINDER = type("application.InvoiceReminderService");
    static final TypeRef STATISTICS = type("application.StatisticsService");

    /**
     * The extended shop with types that use both aggregates: a read model of both named after the order, a use case
     * returning it with its handler and query, a service named after the invoice and one named after neither.
     *
     * @return the model
     */
    static ArchitectureModel subjects() {
        final ArchitectureModel model = extended();
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>(model.types());
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        types.put(SUMMARY, TypeInfo.of(SUMMARY, TypeKind.RECORD).withFields(List.of(field("orderId", ORDER_ID),
            field("invoiceId", INVOICE_ID))));
        roles.put(SUMMARY, ddd(SUMMARY, Role.READ_MODEL, new RoleDetails(null, null, null, null, null, false,
            new java.util.TreeSet<>(Set.of(ORDER, INVOICE)), null, null, null)));
        types.put(SUMMARIES, new TypeInfo(SUMMARIES, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo(
            "execute", List.of(SUMMARIES_QUERY), type("java.util.List"), List.of(), "java.util.List<"
                + SUMMARY.qualifiedName() + ">")), null, null, null));
        roles.put(SUMMARIES, ddd(SUMMARIES, Role.APPLICATION_SERVICE, null));
        types.put(SUMMARIES_HANDLER, new TypeInfo(SUMMARIES_HANDLER, TypeKind.CLASS, new java.util.TreeSet<>(
            Set.of(SUMMARIES)), null, List.of(field("sales", SALES)), null, null, null, null));
        roles.put(SUMMARIES_HANDLER, ddd(SUMMARIES_HANDLER, Role.APPLICATION_SERVICE, null));
        types.put(SUMMARIES_QUERY, TypeInfo.of(SUMMARIES_QUERY, TypeKind.RECORD));
        roles.put(SUMMARIES_QUERY, ddd(SUMMARIES_QUERY, Role.DOMAIN_COMMAND, null));
        types.put(REMINDER, TypeInfo.of(REMINDER, TypeKind.CLASS).withFields(List.of(field("orders", ORDERS),
            field("invoices", INVOICES))));
        roles.put(REMINDER, ddd(REMINDER, Role.APPLICATION_SERVICE, null));
        types.put(STATISTICS, TypeInfo.of(STATISTICS, TypeKind.CLASS).withFields(List.of(field("orders", ORDERS),
            field("invoices", INVOICES))));
        roles.put(STATISTICS, ddd(STATISTICS, Role.APPLICATION_SERVICE, null));
        return new ArchitectureModel(types, roles, null, null, model.scope());
    }

    /** An aggregate in a package sorted before the domain that shares the identity of the orders. */
    static final TypeRef DELIVERY = type("application.ADelivery");

    /**
     * The shop with a delivery aggregate that shares the identity of the order ({@code identityOf}).
     *
     * @return the model
     */
    static ArchitectureModel sharingIdentity() {
        final ArchitectureModel model = model();
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>(model.types());
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        types.put(DELIVERY, TypeInfo.of(DELIVERY, TypeKind.CLASS).withFields(List.of(field("orderId", ORDER_ID))));
        roles.put(DELIVERY, ddd(DELIVERY, Role.AGGREGATE_ROOT, new RoleDetails("orderId", ORDER, null, null, null,
            false, null, null, null, null)));
        return new ArchitectureModel(types, roles, null, null, model.scope());
    }

    static PartitionDeclaration declaration(final String name, final List<String> packages,
            final List<TypeRef> aggregates, final List<TypeRef> classes) {
        return new PartitionDeclaration(name, null, false, null, null, packages.stream().map(ShopModel::pattern)
            .toList(), aggregates, classes, "line 1, column 3");
    }

    static PartitionDeclaration common(final String name, final List<String> packages) {
        return new PartitionDeclaration(name, null, true, null, null, packages.stream().map(ShopModel::pattern)
            .toList(), null, null, null);
    }

    private static FieldInfo field(final String name, final TypeRef type) {
        return new FieldInfo(name, type, Cardinality.ONE);
    }

    private static RoleDetails identity(final String field) {
        return new RoleDetails(field, null, null, null, null, false, null, null, null, null);
    }

    private static RoleDetails aggregate(final TypeRef aggregate) {
        return new RoleDetails(null, null, null, aggregate, null, false, null, null, null, null);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, YAML), List.of()), null);
    }
}
