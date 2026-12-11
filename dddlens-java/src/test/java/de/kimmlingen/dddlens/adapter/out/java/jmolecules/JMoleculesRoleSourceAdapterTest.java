package de.kimmlingen.dddlens.adapter.out.java.jmolecules;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("JMoleculesRoleSourceAdapter")
class JMoleculesRoleSourceAdapterTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.OrderId");
    private static final TypeRef REPOSITORY = TypeRef.of("com.example.Orders");
    private static final TypeRef SERVICE = TypeRef.of("com.example.PlaceOrder");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.OrderRestAdapter");

    @Test
    @DisplayName("reads DDD and hexagonal annotations and jMolecules interfaces with type arguments")
    void shouldReadJMoleculesRoles() {
        final var inventory = TypeInventory.of(List.of(
            annotated(ORDER, "org.jmolecules.ddd.annotation.AggregateRoot"),
            TypeInfo.of(ORDER_ID, TypeKind.RECORD, TypeRef.of("org.jmolecules.ddd.types.Identifier")),
            new TypeInfo(REPOSITORY, TypeKind.INTERFACE,
                new TreeSet<>(List.of(TypeRef.of("org.jmolecules.ddd.types.Repository"))),
                new TreeMap<>(Map.of(TypeRef.of("org.jmolecules.ddd.types.Repository"), List.of(ORDER, ORDER_ID))),
                null, null, null, null),
            annotated(SERVICE, "org.jmolecules.ddd.annotation.Service",
                "org.jmolecules.architecture.hexagonal.PrimaryPort"),
            annotated(ADAPTER, "org.jmolecules.architecture.hexagonal.SecondaryAdapter")));

        final var result = new JMoleculesRoleSourceAdapter().contribute(new SourceContext(
            new DddlensConfiguration(1, "com.example", null, null, null, null, null, null, null, null), inventory,
            new AnalysisInput(null, null)));

        assertThat(result.assignments()).extracting(RoleAssignment::type, RoleAssignment::role)
            .containsExactlyInAnyOrder(
                tuple(ORDER, Role.AGGREGATE_ROOT),
                tuple(ORDER_ID, Role.IDENTITY),
                tuple(REPOSITORY, Role.REPOSITORY),
                tuple(SERVICE, Role.DOMAIN_SERVICE),
                tuple(SERVICE, Role.PRIMARY_PORT),
                tuple(ADAPTER, Role.SECONDARY_ADAPTER));
        assertThat(result.assignments()).allSatisfy(assignment ->
            assertThat(assignment.source().kind()).isEqualTo(RoleSourceKind.JMOLECULES));
        assertThat(result.assignments()).filteredOn(assignment -> assignment.type().equals(REPOSITORY))
            .singleElement().satisfies(assignment -> assertThat(assignment.details().aggregate()).isEqualTo(ORDER));
    }

    private static TypeInfo annotated(final TypeRef type, final String... annotations) {
        final var refs = new TreeSet<TypeRef>();
        for (final String annotation : annotations) {
            refs.add(TypeRef.of(annotation));
        }
        return new TypeInfo(type, TypeKind.CLASS, null, null, null, null, refs, null);
    }
}
