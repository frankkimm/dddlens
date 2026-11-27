package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RelationDerivationTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef ORDER = TypeRef.of(BASE + "domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of(BASE + "domain.OrderId");
    private static final TypeRef LINE = TypeRef.of(BASE + "domain.OrderLine");
    private static final TypeRef MONEY = TypeRef.of(BASE + "domain.Money");
    private static final TypeRef DELIVERY = TypeRef.of(BASE + "domain.Delivery");
    private static final TypeRef INVOICE = TypeRef.of(BASE + "domain.Invoice");
    private static final TypeRef INVOICE_ID = TypeRef.of(BASE + "domain.InvoiceId");
    private static final TypeRef PLACED = TypeRef.of(BASE + "domain.OrderPlaced");
    private static final TypeRef ORDERS = TypeRef.of(BASE + "application.OrderRepository");
    private static final TypeRef PLACE = TypeRef.of(BASE + "application.PlaceOrderUseCase");
    private static final TypeRef HANDLER = TypeRef.of(BASE + "application.PlaceOrderHandler");
    private static final TypeRef COMMAND = TypeRef.of(BASE + "application.PlaceOrderCommand");
    private static final TypeRef SUMMARY = TypeRef.of(BASE + "application.OrderSummary");
    private static final TypeRef SALES = TypeRef.of(BASE + "application.SalesPort");
    private static final TypeRef ARCHIVE = TypeRef.of(BASE + "application.ArchivePort");
    private static final TypeRef HELPER = TypeRef.of(BASE + "application.Helper");
    private static final TypeRef IGNORED = TypeRef.of(BASE + "domain.Ignored");
    private static final TypeRef OUTSIDE = TypeRef.of("org.other.Outside");

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private final RelationDerivation derivation = new RelationDerivation();

    @Test
    void shouldDeriveContainmentWithFieldAndCardinality() {
        assertThat(derive(ClassLinks.none())).contains(
            new Relation(ORDER, LINE, RelationKind.CONTAINS, "lines", Cardinality.MANY),
            new Relation(LINE, MONEY, RelationKind.CONTAINS, "price", Cardinality.ONE),
            new Relation(ORDER, MONEY, RelationKind.CONTAINS, "total", Cardinality.OPTIONAL));
    }

    @Test
    void shouldDeriveTheIdentityAlsoWhenItIsShared() {
        assertThat(derive(ClassLinks.none())).contains(
            new Relation(ORDER, ORDER_ID, RelationKind.IDENTIFIED_BY, "id", Cardinality.ONE),
            new Relation(INVOICE, INVOICE_ID, RelationKind.IDENTIFIED_BY, "invoiceId", Cardinality.ONE));
        final ClassLinks shared = new ClassLinks(new TreeMap<>(Map.of(DELIVERY, ORDER)), null, null, null);

        assertThat(derive(shared))
            .contains(new Relation(DELIVERY, ORDER_ID, RelationKind.IDENTIFIED_BY, "id", Cardinality.ONE))
            .contains(new Relation(DELIVERY, ORDER, RelationKind.REFERENCES_BY_ID, "id", Cardinality.ONE))
            .doesNotContain(new Relation(DELIVERY, ORDER, RelationKind.REFERENCES_BY_ID, "orderId", Cardinality.ONE));
    }

    @Test
    void shouldDeriveReferencesByIdentityToTheOwningAggregate() {
        assertThat(derive(ClassLinks.none())).contains(
            new Relation(INVOICE, ORDER, RelationKind.REFERENCES_BY_ID, "order", Cardinality.ONE),
            new Relation(PLACED, ORDER, RelationKind.REFERENCES_BY_ID, "orderId", Cardinality.ONE),
            new Relation(ORDER, ORDER, RelationKind.REFERENCES_BY_ID, "parent", Cardinality.OPTIONAL));
    }

    @Test
    void shouldDeriveTheAggregateManagedByARepository() {
        assertThat(derive(ClassLinks.none()))
            .contains(Relation.of(ORDERS, ORDER, RelationKind.MANAGES))
            .noneMatch(relation -> relation.kind() == RelationKind.USES && relation.from().equals(ORDERS)
                && relation.to().equals(ORDER));
    }

    @Test
    void shouldDeriveTheProcessingOfACommandLabelledWithTheMethod() {
        assertThat(derive(ClassLinks.none())).contains(
            new Relation(COMMAND, PLACE, RelationKind.PROCESSES, "execute", Cardinality.ONE),
            new Relation(COMMAND, HANDLER, RelationKind.PROCESSES, "execute", Cardinality.ONE));
    }

    @Test
    void shouldDeriveUsedAndProvidedModels() {
        assertThat(derive(ClassLinks.none())).contains(
            new Relation(PLACE, ORDER_ID, RelationKind.PROVIDES, "execute", Cardinality.ONE),
            new Relation(SALES, SUMMARY, RelationKind.PROVIDES, "summaries", Cardinality.ONE),
            new Relation(SALES, MONEY, RelationKind.USES, "summaries", Cardinality.ONE),
            new Relation(HANDLER, ORDERS, RelationKind.USES, "orders", Cardinality.ONE));
    }

    @Test
    void shouldDeriveTheDeclaredDataLinksFromRolesAndConfiguration() {
        final ClassLinks links = new ClassLinks(null, new TreeMap<>(Map.of(SUMMARY, set(ORDER))), null,
            new TreeMap<>(Map.of(ARCHIVE, set(ORDER, OUTSIDE))));

        assertThat(derive(links)).contains(
            Relation.of(SALES, INVOICE, RelationKind.READS_FROM),
            Relation.of(SUMMARY, ORDER, RelationKind.PROJECTED_FROM),
            Relation.of(ARCHIVE, ORDER, RelationKind.WRITES_TO))
            .noneMatch(relation -> relation.to().equals(OUTSIDE));
    }

    @Test
    void shouldDeriveTheImplementedSupertypes() {
        assertThat(derive(ClassLinks.none())).contains(Relation.of(HANDLER, PLACE, RelationKind.IMPLEMENTS));
    }

    @Test
    void shouldLeaveOutTypesOutsideTheScopeIgnoredAndWithoutRole() {
        assertThat(derive(ClassLinks.none()))
            .noneMatch(relation -> Set.of(IGNORED, OUTSIDE, HELPER).contains(relation.to())
                || Set.of(IGNORED, OUTSIDE, HELPER).contains(relation.from()));
    }

    @Test
    void shouldDeriveTheSameRelationsInAFixedOrder() {
        final SortedSet<Relation> first = derive(ClassLinks.none());

        assertThat(new ArrayList<>(derive(ClassLinks.none()))).containsExactlyElementsOf(first);
        assertThat(new ArrayList<>(first)).isSorted();
    }

    @Test
    void shouldDeriveRelationsOfTypesWithOnlyAHexagonalRole() {
        final ArchitectureModel model = model();
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        roles.put(HELPER, new ResolvedRoles(null, new ResolvedRole(new RoleAssignment(HELPER, Role.PRIMARY_PORT,
            RoleDetails.none(), SOURCE), null)));
        final ArchitectureModel withPort = new ArchitectureModel(model.types(), roles, null, null, model.scope());

        assertThat(derivation.derive(withPort, ClassLinks.none()))
            .contains(Relation.of(HANDLER, HELPER, RelationKind.IMPLEMENTS));
    }

    @Test
    void shouldDeriveNothingWithoutRoles() {
        final ArchitectureModel model = new ArchitectureModel(model().types(), new TreeMap<>(), null, null,
            model().scope());

        assertThat(derivation.derive(model, ClassLinks.none())).isEmpty();
    }

    private SortedSet<Relation> derive(final ClassLinks links) {
        return derivation.derive(model(), links);
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS).withFields(List.of(field("id", ORDER_ID, Cardinality.ONE),
            field("lines", LINE, Cardinality.MANY), field("total", MONEY, Cardinality.OPTIONAL),
            field("ignored", IGNORED, Cardinality.ONE), field("outside", OUTSIDE, Cardinality.ONE),
            field("self", ORDER, Cardinality.ONE), field("parent", ORDER_ID, Cardinality.OPTIONAL))));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS).withFields(List.of(field("price", MONEY, Cardinality.ONE))));
        types.put(MONEY, TypeInfo.of(MONEY, TypeKind.RECORD));
        types.put(DELIVERY, TypeInfo.of(DELIVERY, TypeKind.CLASS)
            .withFields(List.of(field("orderId", ORDER_ID, Cardinality.ONE))));
        types.put(INVOICE, TypeInfo.of(INVOICE, TypeKind.CLASS).withFields(List.of(
            field("invoiceId", INVOICE_ID, Cardinality.ONE), field("order", ORDER_ID, Cardinality.ONE))));
        types.put(INVOICE_ID, TypeInfo.of(INVOICE_ID, TypeKind.RECORD));
        types.put(PLACED, TypeInfo.of(PLACED, TypeKind.RECORD)
            .withFields(List.of(field("orderId", ORDER_ID, Cardinality.ONE))));
        types.put(ORDERS, new TypeInfo(ORDERS, TypeKind.INTERFACE, null, null, null, List.of(
            new MethodInfo("save", List.of(ORDER), TypeRef.of("void"), List.of()),
            new MethodInfo("find", List.of(ORDER_ID), TypeRef.of("java.util.Optional"), List.of(),
                "java.util.Optional<" + ORDER + ">")), null, null));
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null,
            List.of(new MethodInfo("execute", List.of(COMMAND), ORDER_ID, List.of())), null, null));
        types.put(HANDLER, new TypeInfo(HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(PLACE, HELPER)), null,
            List.of(field("orders", ORDERS, Cardinality.ONE)), List.of(
                new MethodInfo("execute", List.of(COMMAND), ORDER_ID, List.of(new CallSite(ORDERS, "save"))),
                new MethodInfo("check", List.of(MONEY), TypeRef.of("void"), List.of(), null, false)), null, null));
        types.put(COMMAND, TypeInfo.of(COMMAND, TypeKind.RECORD));
        types.put(SUMMARY, TypeInfo.of(SUMMARY, TypeKind.RECORD));
        types.put(SALES, new TypeInfo(SALES, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo("summaries",
            List.of(MONEY, COMMAND), TypeRef.of("java.util.List"), List.of(), "java.util.List<" + SUMMARY + ">")),
            null, null));
        types.put(ARCHIVE, TypeInfo.of(ARCHIVE, TypeKind.INTERFACE));
        types.put(HELPER, TypeInfo.of(HELPER, TypeKind.INTERFACE));
        types.put(IGNORED, TypeInfo.of(IGNORED, TypeKind.RECORD));
        types.put(OUTSIDE, TypeInfo.of(OUTSIDE, TypeKind.RECORD));

        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, identity("id")));
        roles.put(ORDER_ID, ddd(ORDER_ID, Role.IDENTITY, null));
        roles.put(LINE, ddd(LINE, Role.ENTITY, null));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT, null));
        roles.put(DELIVERY, ddd(DELIVERY, Role.AGGREGATE_ROOT, null));
        roles.put(INVOICE, ddd(INVOICE, Role.AGGREGATE_ROOT, identity("invoiceId")));
        roles.put(INVOICE_ID, ddd(INVOICE_ID, Role.IDENTITY, null));
        roles.put(PLACED, ddd(PLACED, Role.DOMAIN_EVENT, null));
        roles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, RoleDetails.none().withAggregate(ORDER)));
        roles.put(PLACE, ddd(PLACE, Role.APPLICATION_SERVICE, null));
        roles.put(HANDLER, ddd(HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(COMMAND, ddd(COMMAND, Role.DOMAIN_COMMAND, null));
        roles.put(SUMMARY, ddd(SUMMARY, Role.READ_MODEL, null));
        roles.put(SALES, ddd(SALES, Role.OUTBOUND_SERVICE, new RoleDetails(null, null, null, null, null, false, null,
            set(INVOICE), null, null)));
        roles.put(ARCHIVE, ddd(ARCHIVE, Role.OUTBOUND_SERVICE, null));
        roles.put(IGNORED, ddd(IGNORED, Role.VALUE_OBJECT, null));
        roles.put(OUTSIDE, ddd(OUTSIDE, Role.VALUE_OBJECT, null));
        final Scope scope = new Scope(List.of(PackagePattern.relativeTo("", "com.example.shop..")), List.of(), Set.of(IGNORED));
        return new ArchitectureModel(types, roles, null, null, scope);
    }

    private static FieldInfo field(final String name, final TypeRef type, final Cardinality cardinality) {
        return new FieldInfo(name, type, cardinality);
    }

    private static RoleDetails identity(final String field) {
        return RoleDetails.none().withIdentityField(field);
    }

    private static SortedSet<TypeRef> set(final TypeRef... types) {
        return new TreeSet<>(List.of(types));
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role,
            details == null ? RoleDetails.none() : details, SOURCE), null), null);
    }
}
