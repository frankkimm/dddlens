package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Sequences with overloaded methods")
class SequenceOverloadsTest {

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");
    private static final TypeRef VOID = TypeRef.of("void");
    private static final TypeRef PATH = TypeRef.of("java.nio.file.Path");
    private static final TypeRef CONFIGURATION = TypeRef.of("com.example.application.Configuration");
    private static final TypeRef PLACE = TypeRef.of("com.example.application.PlaceOrderUseCase");
    private static final TypeRef HANDLER = TypeRef.of("com.example.application.PlaceOrderHandler");
    private static final TypeRef SERVICE = TypeRef.of("com.example.application.OrderService");
    private static final TypeRef SETTINGS = TypeRef.of("com.example.application.SettingsRepository");
    private static final TypeRef ORDERS = TypeRef.of("com.example.application.OrderRepository");

    @Test
    @DisplayName("follows the overload the call names, whatever the order of the methods")
    void shouldFollowTheCalledOverload() {
        // place(Path) loads the settings and hands over to place(Configuration), which saves the order.
        final MethodInfo outer = new MethodInfo("place", List.of(PATH), VOID, List.of(
            new CallSite(SETTINGS, "load", List.of(PATH)), new CallSite(SERVICE, "place", List.of(CONFIGURATION))));
        final MethodInfo inner = new MethodInfo("place", List.of(CONFIGURATION), VOID, List.of(
            new CallSite(ORDERS, "save", List.of())));

        final String declaredOuterFirst = sequence(List.of(outer, inner));
        final String declaredInnerFirst = sequence(List.of(inner, outer));

        assertThat(declaredOuterFirst).isEqualTo(declaredInnerFirst).contains("load").contains("save");
    }

    private static String sequence(final List<MethodInfo> overloads) {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo("execute",
            List.of(), VOID, List.of())), null, null));
        types.put(HANDLER, new TypeInfo(HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(PLACE)), null, null,
            List.of(new MethodInfo("execute", List.of(), VOID, List.of(new CallSite(SERVICE, "place",
                List.of(PATH))))), null, null));
        types.put(SERVICE, new TypeInfo(SERVICE, TypeKind.CLASS, null, null, null, overloads, null, null));
        types.put(SETTINGS, repository(SETTINGS, new MethodInfo("load", List.of(PATH), VOID, List.of())));
        types.put(ORDERS, repository(ORDERS, new MethodInfo("save", List.of(), VOID, List.of())));
        final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(PLACE, new ResolvedRoles(null, role(PLACE, Role.PRIMARY_PORT)));
        roles.put(HANDLER, new ResolvedRoles(role(HANDLER, Role.APPLICATION_SERVICE), null));
        roles.put(SERVICE, new ResolvedRoles(role(SERVICE, Role.APPLICATION_SERVICE), null));
        roles.put(SETTINGS, new ResolvedRoles(role(SETTINGS, Role.REPOSITORY), null));
        roles.put(ORDERS, new ResolvedRoles(role(ORDERS, Role.REPOSITORY), null));
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, null);
        final RenderingEnvironment environment = new RenderingEnvironment(new DddlensConfiguration(1, "com.example",
            null, null, null, null, null, null, new DddlensConfiguration.DiagramsConfig(true, false, null, null, false,
                true, null), null), new AnalysisInput(null, null), Path.of("out"));
        final List<Diagram> diagrams = new ModelSequenceDiagramAdapter(ignored -> new NoCode()).render(model,
            environment);
        assertThat(diagrams).hasSize(1);
        return diagrams.getFirst().sequence().steps().toString();
    }

    private static TypeInfo repository(final TypeRef type, final MethodInfo method) {
        return new TypeInfo(type, TypeKind.INTERFACE, null, null, null, List.of(method), null, null);
    }

    private static ResolvedRole role(final TypeRef type, final Role role) {
        return new ResolvedRole(RoleAssignment.of(type, role, SOURCE), null);
    }

    /**
     * Code without adapters.
     */
    private static final class NoCode implements AdapterCode {

        @Override
        public List<TypeRef> adapters(final TypeRef port) {
            return List.of();
        }

        @Override
        public List<Step> steps(final TypeRef adapter, final String method, final int parameterCount) {
            return List.of();
        }

        @Override
        public void close() {
            // nothing to release
        }
    }
}
