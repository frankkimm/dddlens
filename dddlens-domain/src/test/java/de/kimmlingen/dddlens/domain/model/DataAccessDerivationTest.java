package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Convention dataAccess: aggregates read, written and projected")
class DataAccessDerivationTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef ORDER = TypeRef.of(BASE + "domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of(BASE + "domain.OrderId");
    private static final TypeRef LINE = TypeRef.of(BASE + "domain.OrderLine");
    private static final TypeRef CUSTOMER = TypeRef.of(BASE + "domain.Customer");
    private static final TypeRef CUSTOMER_ID = TypeRef.of(BASE + "domain.CustomerId");
    private static final TypeRef VIEW = TypeRef.of(BASE + "application.OrderView");
    private static final TypeRef CUSTOMER_ORDERS = TypeRef.of(BASE + "application.CustomerOrders");
    private static final TypeRef QUERY_PORT = TypeRef.of(BASE + "application.OrderQueryPort");
    private static final TypeRef WRITE_PORT = TypeRef.of(BASE + "application.OrderWritePort");
    private static final TypeRef DECLARED_PORT = TypeRef.of(BASE + "application.ArchivePort");
    private static final TypeRef ADAPTER = TypeRef.of(BASE + "adapter.JpaOrderAdapter");
    private static final TypeRef ARCHIVE_ADAPTER = TypeRef.of(BASE + "adapter.ArchiveAdapter");
    private static final TypeRef ORDER_ENTITY = TypeRef.of(BASE + "adapter.OrderEntity");
    private static final TypeRef CUSTOMER_ENTITY = TypeRef.of(BASE + "adapter.CustomerRecordEntity");
    private static final TypeRef MAPPER = TypeRef.of(BASE + "adapter.OrderEntityMapper");
    private static final TypeRef STRING = TypeRef.of("java.lang.String");

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private final DataAccessDerivation derivation = new DataAccessDerivation();

    @Test
    @DisplayName("a port reads and writes the aggregates of the persistence types of its adapter")
    void shouldDeriveWhatAPortReadsAndWrites() {
        final DataAccessDerivation.Derived derived = derivation.derive(model(), ClassLinks.none());

        assertThat(derived.readsFrom()).containsEntry(QUERY_PORT, new TreeSet<>(Set.of(ORDER, CUSTOMER)))
            .doesNotContainKey(WRITE_PORT);
        assertThat(derived.writesTo()).containsEntry(WRITE_PORT, new TreeSet<>(Set.of(ORDER, CUSTOMER)))
            .doesNotContainKey(QUERY_PORT);
    }

    @Test
    @DisplayName("a read model is projected from the aggregates its fields name, also through another read model")
    void shouldDeriveTheSourcesOfAReadModel() {
        final DataAccessDerivation.Derived derived = derivation.derive(model(), ClassLinks.none());

        assertThat(derived.projectionOf()).containsEntry(VIEW, new TreeSet<>(Set.of(ORDER)))
            .containsEntry(CUSTOMER_ORDERS, new TreeSet<>(Set.of(CUSTOMER, ORDER)));
    }

    @Test
    @DisplayName("declared links win: nothing is derived for a type that declares some")
    void shouldKeepDeclaredLinks() {
        final ClassLinks declared = new ClassLinks(null, new TreeMap<>(Map.of(VIEW, new TreeSet<>(Set.of(CUSTOMER)))),
            null, null);

        final DataAccessDerivation.Derived derived = derivation.derive(model(), declared);

        assertThat(derived.projectionOf()).doesNotContainKey(VIEW)
            .containsEntry(CUSTOMER_ORDERS, new TreeSet<>(Set.of(CUSTOMER)));
        assertThat(derived.readsFrom()).doesNotContainKey(DECLARED_PORT);
        assertThat(derivation.derive(model(), declared, true).projectionOf()).containsEntry(VIEW,
            new TreeSet<>(Set.of(ORDER)));
    }

    @Test
    @DisplayName("an adapter inheriting the role of a port inherits its derived links")
    void shouldGiveTheLinksToTheInheritingAdapter() {
        final DataAccessDerivation.Derived derived = derivation.derive(model(), ClassLinks.none());

        assertThat(derived.readsFrom()).containsEntry(ADAPTER, new TreeSet<>(Set.of(ORDER, CUSTOMER)));
        assertThat(derived.writesTo()).doesNotContainKey(ADAPTER);
    }

    @Test
    @DisplayName("applying puts the links into the roles and adds the relations")
    void shouldApplyTheLinks() {
        final ArchitectureModel applied = derivation.apply(model(), ClassLinks.none());

        assertThat(applied.rolesOf(QUERY_PORT).dddRole().orElseThrow().details().readsFrom())
            .containsExactlyInAnyOrder(ORDER, CUSTOMER);
        assertThat(applied.rolesOf(VIEW).dddRole().orElseThrow().details().projectionOf()).containsExactly(ORDER);
        assertThat(applied.relations()).contains(Relation.of(QUERY_PORT, ORDER, RelationKind.READS_FROM),
            Relation.of(WRITE_PORT, CUSTOMER, RelationKind.WRITES_TO),
            Relation.of(CUSTOMER_ORDERS, CUSTOMER, RelationKind.PROJECTED_FROM));
    }

    @Test
    @DisplayName("an application without aggregates gets nothing")
    void shouldDeriveNothingWithoutAggregates() {
        final ArchitectureModel model = model();
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        roles.remove(ORDER);
        roles.remove(CUSTOMER);

        assertThat(derivation.derive(new ArchitectureModel(model.types(), roles, null, null, null, model.adapters()),
            ClassLinks.none()).isEmpty()).isTrue();
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, type(ORDER, TypeKind.CLASS, List.of(new FieldInfo("orderId", ORDER_ID, Cardinality.ONE),
            new FieldInfo("lines", LINE, Cardinality.MANY), new FieldInfo("customer", CUSTOMER_ID, Cardinality.ONE)),
            List.of()));
        types.put(ORDER_ID, type(ORDER_ID, TypeKind.RECORD, List.of(), List.of()));
        types.put(LINE, type(LINE, TypeKind.CLASS, List.of(), List.of()));
        types.put(CUSTOMER, type(CUSTOMER, TypeKind.CLASS, List.of(new FieldInfo("customerId", CUSTOMER_ID,
            Cardinality.ONE)), List.of()));
        types.put(CUSTOMER_ID, type(CUSTOMER_ID, TypeKind.RECORD, List.of(), List.of()));
        // the identity of the customer only by its name, the order by a part of it
        types.put(VIEW, type(VIEW, TypeKind.RECORD, List.of(new FieldInfo("orderId", STRING, Cardinality.ONE),
            new FieldInfo("lines", LINE, Cardinality.MANY), new FieldInfo("buyer", CUSTOMER_ID, Cardinality.ONE)),
            List.of()));
        types.put(CUSTOMER_ORDERS, type(CUSTOMER_ORDERS, TypeKind.RECORD, List.of(new FieldInfo("customerIds",
            STRING, Cardinality.MANY), new FieldInfo("orders", VIEW, Cardinality.MANY)), List.of()));
        types.put(QUERY_PORT, type(QUERY_PORT, TypeKind.INTERFACE, List.of(), List.of(new MethodInfo("findAll",
            List.of(), VIEW, List.of()), new MethodInfo("existsById", List.of(ORDER_ID), TypeRef.of("boolean"),
                List.of()))));
        types.put(WRITE_PORT, type(WRITE_PORT, TypeKind.INTERFACE, List.of(), List.of(new MethodInfo("createBatch",
            List.of(ORDER), TypeRef.of("void"), List.of()), new MethodInfo("deleteAll", List.of(),
                TypeRef.of("void"), List.of()))));
        types.put(DECLARED_PORT, type(DECLARED_PORT, TypeKind.INTERFACE, List.of(), List.of(new MethodInfo("find",
            List.of(), ORDER, List.of()))));
        types.put(ADAPTER, new TypeInfo(ADAPTER, TypeKind.CLASS, new TreeSet<>(Set.of(QUERY_PORT, WRITE_PORT)), null,
            List.of(), List.of(), null, null));
        types.put(ARCHIVE_ADAPTER, new TypeInfo(ARCHIVE_ADAPTER, TypeKind.CLASS, new TreeSet<>(Set.of(DECLARED_PORT)),
            null, List.of(), List.of(), null, null));
        types.put(ORDER_ENTITY, type(ORDER_ENTITY, TypeKind.CLASS, List.of(), List.of()));
        types.put(CUSTOMER_ENTITY, type(CUSTOMER_ENTITY, TypeKind.CLASS, List.of(), List.of()));
        types.put(MAPPER, type(MAPPER, TypeKind.INTERFACE, List.of(), List.of()));

        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        ddd(roles, ORDER, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("orderId"));
        ddd(roles, CUSTOMER, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("customerId"));
        ddd(roles, ORDER_ID, Role.IDENTITY, RoleDetails.none());
        ddd(roles, CUSTOMER_ID, Role.IDENTITY, RoleDetails.none());
        ddd(roles, LINE, Role.ENTITY, RoleDetails.none());
        ddd(roles, VIEW, Role.READ_MODEL, RoleDetails.none());
        ddd(roles, CUSTOMER_ORDERS, Role.READ_MODEL, RoleDetails.none());
        ddd(roles, QUERY_PORT, Role.OUTBOUND_SERVICE, RoleDetails.none());
        ddd(roles, WRITE_PORT, Role.OUTBOUND_SERVICE, RoleDetails.none());
        ddd(roles, DECLARED_PORT, Role.OUTBOUND_SERVICE, new RoleDetails(null, null, null, null, null, false, null,
            new TreeSet<>(Set.of(CUSTOMER)), null, null));
        roles.put(ADAPTER, new ResolvedRoles(new ResolvedRole(new RoleAssignment(ADAPTER, Role.OUTBOUND_SERVICE,
            RoleDetails.none(), RoleSource.of(RoleSourceKind.HEURISTIC, "inheritRoleToSubtypes via OrderQueryPort")),
            null), null));

        final AdapterModel adapters = new AdapterModel(null, null, null, List.of(
            new OutboundAdapterInfo(ADAPTER, false, List.of(QUERY_PORT, WRITE_PORT), List.of(),
                List.of(ORDER_ENTITY, CUSTOMER_ENTITY)),
            new OutboundAdapterInfo(ARCHIVE_ADAPTER, false, List.of(DECLARED_PORT), List.of(), List.of(ORDER_ENTITY))),
            List.of(new PersistenceEntity(ORDER_ENTITY, "OrderEntity", "orders", true, null, null),
                new PersistenceEntity(CUSTOMER_ENTITY, "CustomerRecordEntity", "customers", true, null, null)),
            null, List.of(new MapperInfo(MAPPER, "OrderEntityMapper", null, List.of(new MapperInfo.TypeMapping(
                ORDER_ENTITY, ORDER), new MapperInfo.TypeMapping(ORDER_ID, ORDER_ENTITY)))), null, null, null, null);
        return new ArchitectureModel(types, roles, null, null, null, adapters);
    }

    private static TypeInfo type(final TypeRef type, final TypeKind kind, final List<FieldInfo> fields,
            final List<MethodInfo> methods) {
        return new TypeInfo(type, kind, null, null, fields, methods, null, null);
    }

    private static void ddd(final SortedMap<TypeRef, ResolvedRoles> roles, final TypeRef type, final Role role,
            final RoleDetails details) {
        roles.put(type, new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, SOURCE), null),
            null));
    }
}
