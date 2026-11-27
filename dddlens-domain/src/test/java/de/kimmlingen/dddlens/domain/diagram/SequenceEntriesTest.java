package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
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
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Use cases with sequence diagrams")
class SequenceEntriesTest {

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private static final TypeRef VOID = TypeRef.of("void");

    private static final TypeRef PLACE = TypeRef.of("com.example.app.PlaceOrderUseCase");
    private static final TypeRef COMMAND = TypeRef.of("com.example.app.PlaceOrderCommand");
    private static final TypeRef DELETE = TypeRef.of("com.example.app.DeleteOrderUseCase");
    private static final TypeRef FIND = TypeRef.of("com.example.app.FindOrdersUseCase");
    private static final TypeRef QUERY = TypeRef.of("com.example.app.FindOrdersQuery");
    private static final TypeRef ALL = TypeRef.of("com.example.app.GetAllOrdersUseCase");
    private static final TypeRef ALL_HANDLER = TypeRef.of("com.example.app.GetAllOrdersHandler");
    private static final TypeRef COUNT = TypeRef.of("com.example.app.CountOrdersUseCase");
    private static final TypeRef EMPTY = TypeRef.of("com.example.app.MarkerUseCase");
    private static final TypeRef ARCHIVE = TypeRef.of("com.example.app.ArchiveOrderUseCase");
    private static final TypeRef STORE = TypeRef.of("com.example.app.OrderStorePort");
    private static final TypeRef STRATEGY = TypeRef.of("com.example.app.ImportStrategy");
    private static final TypeRef IMPORTER = TypeRef.of("com.example.app.ImportHandler");

    private final SequenceEntries entries = new SequenceEntries(model());

    @Test
    @DisplayName("takes inbound ports and application service interfaces as use cases, whatever their methods take, "
        + "and leaves out the reading ones, outbound ports and services called by other services")
    void shouldTakeTheWritingUseCases() {
        assertThat(entries.useCases(false)).containsExactly(ARCHIVE, COUNT, DELETE, PLACE);
    }

    @Test
    @DisplayName("takes the reading use cases as well when all use cases are asked for")
    void shouldTakeAllUseCases() {
        assertThat(entries.useCases(true)).containsExactly(ARCHIVE, COUNT, DELETE, FIND, ALL, PLACE);
    }

    @Test
    @DisplayName("knows a reading use case by a query parameter or a query handler")
    void shouldKnowReadingUseCases() {
        assertThat(entries.reads(FIND)).as("takes a query").isTrue();
        assertThat(entries.reads(ALL)).as("implemented by a query handler").isTrue();
        assertThat(entries.reads(COUNT)).as("plain values tell nothing").isFalse();
        assertThat(entries.isQuery(QUERY)).isTrue();
        assertThat(entries.isQuery(COMMAND)).isFalse();
    }

    @Test
    @DisplayName("takes the application service classes as use cases when there are no use case interfaces, "
        + "but not those called by other services")
    void shouldTakeServiceClassesWithoutInterfaces() {
        final TypeRef booking = TypeRef.of("com.example.app.BookingService");
        final TypeRef routing = TypeRef.of("com.example.app.RoutingService");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(booking, new TypeInfo(booking, TypeKind.CLASS, null, null, null, List.of(new MethodInfo(
            "bookNewCargo", List.of(TypeRef.of("java.lang.String")), VOID, List.of(new CallSite(routing,
                "route")))), null, null));
        types.put(routing, new TypeInfo(routing, TypeKind.CLASS, null, null, null, List.of(method("route")), null,
            null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(booking, new ResolvedRoles(role(booking, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        roles.put(routing, new ResolvedRoles(role(routing, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        final ArchitectureModel layered = new ArchitectureModel(types, roles, null, null, new Scope(List.of(
            PackagePattern.relativeTo("", "com.example..")), List.of(), Set.of()));

        assertThat(new SequenceEntries(layered).useCases(false)).containsExactly(booking);
        assertThat(entries.useCases(true)).as("with use case interfaces the classes stay out")
            .doesNotContain(IMPORTER);
    }

    @Test
    @DisplayName("keeps a use case called by a facade that offers itself through other interfaces")
    void shouldKeepUseCasesCalledByFacades() {
        final TypeRef booking = TypeRef.of("com.example.app.BookingService");
        final TypeRef facade = TypeRef.of("com.example.web.DefaultBookingFacade");
        final TypeRef facadeInterface = TypeRef.of("com.example.web.BookingFacade");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(booking, port(booking, method("bookNewCargo", TypeRef.of("java.lang.String"))));
        types.put(facadeInterface, port(facadeInterface, method("book")));
        types.put(facade, new TypeInfo(facade, TypeKind.CLASS, new TreeSet<>(Set.of(facadeInterface)), null, null,
            List.of(new MethodInfo("book", List.of(), VOID, List.of(new CallSite(booking, "bookNewCargo")))), null,
            null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(booking, new ResolvedRoles(role(booking, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        roles.put(facade, new ResolvedRoles(role(facade, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, new Scope(List.of(
            PackagePattern.relativeTo("", "com.example..")), List.of(), Set.of()));

        assertThat(new SequenceEntries(model).useCases(true)).containsExactly(booking);
        assertThat(entries.useCases(true)).as("a strategy called by a handler stays a building block")
            .doesNotContain(STRATEGY);
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(PLACE, port(PLACE, method("execute", COMMAND)));
        types.put(COMMAND, TypeInfo.of(COMMAND, TypeKind.RECORD));
        types.put(DELETE, port(DELETE, method("execute", TypeRef.of("long"))));
        types.put(FIND, port(FIND, method("execute", QUERY)));
        types.put(QUERY, TypeInfo.of(QUERY, TypeKind.RECORD));
        types.put(ALL, port(ALL, method("execute")));
        types.put(ALL_HANDLER, new TypeInfo(ALL_HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(ALL)), null, null,
            List.of(method("execute")), null, null));
        types.put(COUNT, port(COUNT, method("execute")));
        types.put(EMPTY, port(EMPTY));
        types.put(ARCHIVE, port(ARCHIVE, method("execute", TypeRef.of("long"))));
        types.put(STORE, port(STORE, method("save", COMMAND)));
        types.put(STRATEGY, port(STRATEGY, method("run", TypeRef.of("long"))));
        types.put(IMPORTER, new TypeInfo(IMPORTER, TypeKind.CLASS, null, null, null, List.of(new MethodInfo(
            "execute", List.of(), VOID, List.of(new CallSite(STRATEGY, "run")))), null, null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        for (final TypeRef port : List.of(PLACE, DELETE, FIND, ALL, COUNT, EMPTY)) {
            roles.put(port, new ResolvedRoles(role(port, Role.APPLICATION_SERVICE, RoleDetails.none()),
                role(port, Role.PRIMARY_PORT, RoleDetails.none())));
        }
        roles.put(ARCHIVE, new ResolvedRoles(role(ARCHIVE, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        roles.put(STORE, new ResolvedRoles(null, role(STORE, Role.SECONDARY_PORT, RoleDetails.none())));
        roles.put(STRATEGY, new ResolvedRoles(role(STRATEGY, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        roles.put(IMPORTER, new ResolvedRoles(role(IMPORTER, Role.APPLICATION_SERVICE, RoleDetails.none()), null));
        roles.put(COMMAND, new ResolvedRoles(role(COMMAND, Role.DOMAIN_COMMAND, RoleDetails.none()), null));
        roles.put(QUERY, new ResolvedRoles(role(QUERY, Role.DOMAIN_COMMAND, new RoleDetails(null, null, null, null,
            null, true, null, null, null, null)), null));
        roles.put(ALL_HANDLER, new ResolvedRoles(role(ALL_HANDLER, Role.QUERY_HANDLER, RoleDetails.none()), null));
        return new ArchitectureModel(types, roles, null, null, new Scope(List.of(PackagePattern.relativeTo("",
            "com.example..")), List.of(), Set.of()));
    }

    private static TypeInfo port(final TypeRef type, final MethodInfo... methods) {
        return new TypeInfo(type, TypeKind.INTERFACE, null, null, null, List.of(methods), null, null);
    }

    private static MethodInfo method(final String name, final TypeRef... parameters) {
        return new MethodInfo(name, List.of(parameters), VOID, List.of());
    }

    private static ResolvedRole role(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRole(new RoleAssignment(type, role, details, SOURCE), null);
    }
}
