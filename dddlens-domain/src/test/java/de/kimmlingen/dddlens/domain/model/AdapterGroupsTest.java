package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment.Basis;
import de.kimmlingen.dddlens.domain.context.PartitionAssignments;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Convention adapterGroups: outbound adapters grouped by their aggregate")
class AdapterGroupsTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef ORDER = TypeRef.of(BASE + "domain.Order");
    private static final TypeRef CUSTOMER = TypeRef.of(BASE + "domain.Customer");
    private static final TypeRef ORDER_ENTITY = TypeRef.of(BASE + "adapter.OrderEntity");
    private static final TypeRef CUSTOMER_ENTITY = TypeRef.of(BASE + "adapter.CustomerEntity");
    private static final TypeRef ORDER_PORT = TypeRef.of(BASE + "application.OrderStorePort");
    private static final TypeRef REPORT_PORT = TypeRef.of(BASE + "application.ReportPort");
    private static final TypeRef LEGACY_PORT = TypeRef.of(BASE + "application.LegacyPort");
    private static final TypeRef MAIL_PORT = TypeRef.of(BASE + "application.MailPort");
    private static final TypeRef ORDER_ADAPTER = TypeRef.of(BASE + "adapter.OrderStoreAdapter");
    private static final TypeRef REPORT_ADAPTER = TypeRef.of(BASE + "adapter.ReportAdapter");
    private static final TypeRef LEGACY_ADAPTER = TypeRef.of(BASE + "adapter.LegacyAdapter");
    private static final TypeRef MAIL_ADAPTER = TypeRef.of(BASE + "adapter.MailAdapter");
    private static final TypeRef MAPPER = TypeRef.of(BASE + "adapter.EntityMapper");

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private final DataAccessDerivation derivation = new DataAccessDerivation();

    @Test
    @DisplayName("groups by the aggregate of the persistence types, of several by the part of the ports")
    void shouldGroupByTheAggregate() {
        final Map<TypeRef, TypeRef> derived = derivation.adapterAggregate(model(), Set.of());

        assertThat(derived).containsEntry(ORDER_ADAPTER, ORDER).containsEntry(REPORT_ADAPTER, CUSTOMER)
            .containsEntry(LEGACY_ADAPTER, ORDER).doesNotContainKey(MAIL_ADAPTER);
    }

    @Test
    @DisplayName("keeps the declared groups first and names the derived ones after their aggregate")
    void shouldKeepTheDeclaredGroups() {
        final Map<String, List<TypeRef>> declared = new LinkedHashMap<>();
        declared.put("Legacy", List.of(LEGACY_ADAPTER));

        final Map<String, List<TypeRef>> groups = derivation.adapterGroups(model(), declared);

        assertThat(groups).containsExactly(Map.entry("Legacy", List.of(LEGACY_ADAPTER)),
            Map.entry("Customer", List.of(REPORT_ADAPTER)), Map.entry("Order", List.of(ORDER_ADAPTER)));
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        for (final TypeRef type : List.of(ORDER_ENTITY, CUSTOMER_ENTITY, ORDER_PORT, REPORT_PORT, LEGACY_PORT,
            MAIL_PORT, ORDER_ADAPTER, REPORT_ADAPTER, LEGACY_ADAPTER, MAIL_ADAPTER, MAPPER)) {
            types.put(type, TypeInfo.of(type, TypeKind.CLASS));
        }
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS).withFields(List.of(new FieldInfo("orderId",
            TypeRef.of("java.lang.String"), Cardinality.ONE))));
        types.put(CUSTOMER, TypeInfo.of(CUSTOMER, TypeKind.CLASS));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        ddd(roles, ORDER, Role.AGGREGATE_ROOT, RoleDetails.none());
        ddd(roles, CUSTOMER, Role.AGGREGATE_ROOT, RoleDetails.none());
        ddd(roles, ORDER_PORT, Role.OUTBOUND_SERVICE, RoleDetails.none());
        ddd(roles, REPORT_PORT, Role.OUTBOUND_SERVICE, RoleDetails.none());
        ddd(roles, MAIL_PORT, Role.OUTBOUND_SERVICE, RoleDetails.none());
        // a port without persistence types of its adapter: its declared reading decides
        ddd(roles, LEGACY_PORT, Role.OUTBOUND_SERVICE, new RoleDetails(null, null, null, null, null, false, null,
            new TreeSet<>(Set.of(ORDER)), null, null));
        final AdapterModel adapters = new AdapterModel(null, null, null, List.of(
            new OutboundAdapterInfo(ORDER_ADAPTER, false, List.of(ORDER_PORT), List.of(), List.of(ORDER_ENTITY)),
            new OutboundAdapterInfo(REPORT_ADAPTER, false, List.of(REPORT_PORT), List.of(),
                List.of(ORDER_ENTITY, CUSTOMER_ENTITY)),
            new OutboundAdapterInfo(LEGACY_ADAPTER, false, List.of(LEGACY_PORT), List.of(), List.of()),
            new OutboundAdapterInfo(MAIL_ADAPTER, false, List.of(MAIL_PORT), List.of(), List.of())),
            List.of(new PersistenceEntity(ORDER_ENTITY, "OrderEntity", "orders", true, null, null),
                new PersistenceEntity(CUSTOMER_ENTITY, "CustomerEntity", "customers", true, null, null)),
            null, List.of(new MapperInfo(MAPPER, "EntityMapper", null, List.of(new MapperInfo.TypeMapping(
                ORDER_ENTITY, ORDER), new MapperInfo.TypeMapping(CUSTOMER_ENTITY, CUSTOMER)))), null, null, null,
            null);
        final SortedMap<TypeRef, PartitionAssignment> byType = new TreeMap<>();
        byType.put(ORDER, new PartitionAssignment(ORDER, "Ordering", Basis.AGGREGATE, null));
        byType.put(CUSTOMER, new PartitionAssignment(CUSTOMER, "Reporting", Basis.AGGREGATE, null));
        byType.put(REPORT_PORT, new PartitionAssignment(REPORT_PORT, "Reporting", Basis.CLASS, null));
        final PartitionAssignments assignments = new PartitionAssignments(PartitionKind.AREA, List.of(
            new Partition("Ordering", null, false, null, "ord", false),
            new Partition("Reporting", null, false, null, "rep", false)), byType, true);
        return new ArchitectureModel(types, roles, null, null, null, adapters)
            .withPartitioning(new Partitioning(assignments, null, null, null));
    }

    private static void ddd(final SortedMap<TypeRef, ResolvedRoles> roles, final TypeRef type, final Role role,
            final RoleDetails details) {
        roles.put(type, new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, SOURCE), null),
            null));
    }
}
