package de.kimmlingen.dddlens.domain.diagram;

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
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EnhancementPlan")
class EnhancementPlanTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef MARKED = TypeRef.of("com.example.domain.Invoice");
    private static final TypeRef STATUS = TypeRef.of("com.example.domain.OrderStatus");
    private static final TypeRef PORT = TypeRef.of("com.example.application.SourcePort");

    @Test
    @DisplayName("weaves DDD roles from configuration only, never code roles, hexagonal roles or enums")
    void shouldWeaveConfiguredDddRolesOnly() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        List.of(ORDER, MARKED, PORT).forEach(type -> types.put(type, TypeInfo.of(type, TypeKind.CLASS)));
        types.put(STATUS, TypeInfo.of(STATUS, TypeKind.ENUM));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(ORDER, new ResolvedRoles(resolved(ORDER, Role.AGGREGATE_ROOT, RoleSourceKind.YAML_CLASS), null));
        roles.put(MARKED, new ResolvedRoles(resolved(MARKED, Role.AGGREGATE_ROOT, RoleSourceKind.CODE_MARKER_DLC),
            null));
        roles.put(STATUS, new ResolvedRoles(resolved(STATUS, Role.VALUE_OBJECT, RoleSourceKind.YAML_RULE), null));
        roles.put(PORT, new ResolvedRoles(null, resolved(PORT, Role.SECONDARY_PORT, RoleSourceKind.YAML_RULE)));

        final EnhancementPlan plan = EnhancementPlan.of(new ArchitectureModel(types, roles, null, null, null));

        assertThat(plan.entries()).containsOnlyKeys(ORDER);
    }

    @Test
    @DisplayName("never weaves application models, DomainLifeCycles has no marker for them")
    void shouldNotWeaveApplicationModels() {
        final TypeRef result = TypeRef.of("com.example.application.ImportResult");
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(result, TypeInfo.of(result, TypeKind.RECORD));
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(result, new ResolvedRoles(resolved(result, Role.APPLICATION_MODEL, RoleSourceKind.YAML_RULE),
            null));
        roles.put(ORDER, new ResolvedRoles(resolved(ORDER, Role.AGGREGATE_ROOT, RoleSourceKind.YAML_CLASS), null));

        final EnhancementPlan plan = EnhancementPlan.of(new ArchitectureModel(types, roles, null, null, null));

        assertThat(plan.entries()).containsOnlyKeys(ORDER);
    }

    private static ResolvedRole resolved(final TypeRef type, final Role role, final RoleSourceKind kind) {
        return new ResolvedRole(new RoleAssignment(type, role, RoleDetails.none(), RoleSource.of(kind, "test")),
            List.of());
    }
}
