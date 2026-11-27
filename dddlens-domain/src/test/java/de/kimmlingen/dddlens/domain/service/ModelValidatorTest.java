package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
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
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ModelValidator")
class ModelValidatorTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.domain.OrderId");
    private static final TypeRef REPOSITORY = TypeRef.of("com.example.domain.OrderRepository");
    private static final TypeRef HELPER = TypeRef.of("com.example.domain.Helper");
    private static final TypeRef STATUS = TypeRef.of("com.example.domain.OrderStatus");
    private static final RoleSource YAML = RoleSource.of(RoleSourceKind.YAML_CLASS, "test");
    private static final Scope SCOPE = new Scope(List.of(new PackagePattern("com.example.domain..")), List.of(),
        Set.of());

    private final ModelValidator validator = new ModelValidator();

    @Test
    @DisplayName("derives the only identity field and accepts a repository with aggregate")
    void shouldDeriveIdentityField() {
        final var validation = validator.validate(types(), Map.of(
            ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none()),
            ORDER_ID, ddd(ORDER_ID, Role.IDENTITY, RoleDetails.none()),
            REPOSITORY, ddd(REPOSITORY, Role.REPOSITORY, RoleDetails.none().withAggregate(ORDER)),
            HELPER, ddd(HELPER, Role.VALUE_OBJECT, RoleDetails.none())), SCOPE);

        assertThat(validation.findings()).isEmpty();
        assertThat(validation.roles().get(ORDER).ddd().details().identityField()).isEqualTo("orderId");
    }

    @Test
    @DisplayName("reports a missing identity, a repository without aggregate and unassigned types except enums")
    void shouldReportStructuralErrors() {
        final var validation = validator.validate(types(), Map.of(
            ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none()),
            REPOSITORY, ddd(REPOSITORY, Role.REPOSITORY, RoleDetails.none())), SCOPE);

        assertThat(validation.findings()).extracting(Finding::category).containsExactlyInAnyOrder(
            FindingCategory.MISSING_IDENTITY, FindingCategory.REPOSITORY_WITHOUT_AGGREGATE,
            FindingCategory.UNASSIGNED_IN_SCOPE, FindingCategory.UNASSIGNED_IN_SCOPE);
    }

    @Test
    @DisplayName("reports an explicit identity field whose type is no identity")
    void shouldReportIdentityWithoutRole() {
        final var validation = validator.validate(types(), Map.of(
            ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("orderId"))),
            Scope.empty());

        assertThat(validation.findings()).extracting(Finding::category)
            .containsExactly(FindingCategory.IDENTITY_NOT_IDENTITY);
    }

    @Test
    @DisplayName("accepts an explicit identity field of a value type of the JDK, but not without naming it")
    void shouldAcceptExplicitJdkIdentity() {
        final TypeRef book = TypeRef.of("com.example.model.Book");
        final var types = new TreeMap<>(types());
        types.put(book, TypeInfo.of(book, TypeKind.CLASS).withFields(List.of(new FieldInfo("isbn",
            TypeRef.of("java.lang.String"), Cardinality.ONE))));

        final var explicit = validator.validate(types, Map.of(book, ddd(book, Role.AGGREGATE_ROOT,
            RoleDetails.none().withIdentityField("isbn"))), Scope.empty());
        final var implicit = validator.validate(types, Map.of(book, ddd(book, Role.AGGREGATE_ROOT,
            RoleDetails.none())), Scope.empty());

        assertThat(explicit.findings()).isEmpty();
        assertThat(explicit.roles().get(book).ddd().details().identityField()).isEqualTo("isbn");
        assertThat(implicit.findings()).extracting(Finding::category)
            .containsExactly(FindingCategory.MISSING_IDENTITY);
        assertThat(ModelValidator.jdkValue(TypeRef.of("long"))).isTrue();
        assertThat(ModelValidator.jdkValue(TypeRef.of("java.util.UUID"))).isTrue();
        assertThat(ModelValidator.jdkValue(TypeRef.of("java.util.List"))).isFalse();
        assertThat(ModelValidator.jdkValue(TypeRef.of("com.example.OrderId"))).isFalse();
    }

    @Test
    @DisplayName("needs no role for enums, exceptions at any depth and builders nested in a type")
    void shouldNotNeedRolesForTechnicalTypes() {
        final TypeRef base = TypeRef.of("com.example.model.DomainException");
        final TypeRef unknown = TypeRef.of("com.example.model.UnknownCargoException");
        final TypeRef builder = TypeRef.of("com.example.model.Voyage$Builder");
        final TypeRef status = TypeRef.of("com.example.model.Status");
        final TypeRef cargo = TypeRef.of("com.example.model.Cargo");
        final Map<TypeRef, TypeInfo> types = Map.of(
            base, new TypeInfo(base, TypeKind.CLASS, new java.util.TreeSet<>(List.of(TypeRef.of(
                "java.lang.RuntimeException"))), null, List.of(), List.of(), null, null, null),
            unknown, new TypeInfo(unknown, TypeKind.CLASS, new java.util.TreeSet<>(List.of(base)), null, List.of(),
                List.of(), null, null, null),
            builder, TypeInfo.of(builder, TypeKind.CLASS),
            status, TypeInfo.of(status, TypeKind.ENUM),
            cargo, TypeInfo.of(cargo, TypeKind.CLASS));

        assertThat(ModelValidator.needsRole(unknown, types)).isFalse();
        assertThat(ModelValidator.needsRole(builder, types)).isFalse();
        assertThat(ModelValidator.needsRole(status, types)).isFalse();
        assertThat(ModelValidator.needsRole(cargo, types)).isTrue();
    }

    @Test
    @DisplayName("finds an explicit identity field declared in a superclass")
    void shouldFindInheritedIdentityField() {
        final TypeRef base = TypeRef.of("com.example.model.BaseEntity");
        final TypeRef owner = TypeRef.of("com.example.model.Owner");
        final var types = new TreeMap<>(types());
        types.put(base, TypeInfo.of(base, TypeKind.ABSTRACT_CLASS).withFields(List.of(new FieldInfo("id",
            TypeRef.of("java.lang.Integer"), Cardinality.ONE))));
        types.put(owner, new TypeInfo(owner, TypeKind.CLASS, new java.util.TreeSet<>(List.of(base)), null, List.of(),
            List.of(), null, null, null));

        final var validation = validator.validate(types, Map.of(owner, ddd(owner, Role.AGGREGATE_ROOT,
            RoleDetails.none().withIdentityField("id"))), Scope.empty());

        assertThat(validation.findings()).isEmpty();
        assertThat(validation.roles().get(owner).ddd().details().identityField()).isEqualTo("id");
    }

    @Test
    @DisplayName("reports when no type has any role")
    void shouldReportNoRoles() {
        assertThat(validator.validate(types(), Map.of(), Scope.empty()).findings())
            .extracting(Finding::category).containsExactly(FindingCategory.NO_ROLES_AT_ALL);
    }

    private static Map<TypeRef, TypeInfo> types() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS)
            .withFields(List.of(new FieldInfo("orderId", ORDER_ID, Cardinality.ONE))));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(REPOSITORY, TypeInfo.of(REPOSITORY, TypeKind.INTERFACE));
        types.put(HELPER, TypeInfo.of(HELPER, TypeKind.CLASS));
        types.put(STATUS, TypeInfo.of(STATUS, TypeKind.ENUM));
        return types;
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, YAML), List.of()), null);
    }
}
