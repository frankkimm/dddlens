package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UseCaseKinds")
class UseCaseKindsTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef LOOKUP = type("application.LookupUseCase");
    private static final TypeRef LOOKUP_HANDLER = type("application.LookupHandler");
    private static final TypeRef INNER = type("application.InnerUseCase");
    private static final TypeRef INNER_HANDLER = type("application.InnerHandler");
    private static final TypeRef QUERY = type("application.LookupQuery");
    private static final TypeRef PORT = type("application.OrderPort");
    private static final TypeRef ADAPTER = type("adapter.out.OrderAdapter");
    private static final RoleSource YAML = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private static TypeRef type(final String name) {
        return TypeRef.of(BASE + name);
    }

    @Test
    @DisplayName("takes a use case with plain parameters that reaches only reading tables as reading")
    void shouldReadWithOnlyReadingTables() {
        final ArchitectureModel model = model(false, call(PORT, "find"));

        assertThat(kind(model, rims(step("find", table(AccessKind.READ))))).isEqualTo(AccessKind.READ);
    }

    @Test
    @DisplayName("takes a use case that also reaches a writing table as writing")
    void shouldWriteWithAWritingTable() {
        final ArchitectureModel model = model(false, call(PORT, "find"), call(PORT, "save"));

        assertThat(kind(model, rims(step("find", table(AccessKind.READ)), step("save", table(AccessKind.WRITE)))))
            .isEqualTo(AccessKind.WRITE);
    }

    @Test
    @DisplayName("keeps the former rule without any access reached: writing without query")
    void shouldWriteWithoutAnyAccess() {
        final ArchitectureModel model = model(false, call(PORT, "process"));

        assertThat(kind(model, rims())).isEqualTo(AccessKind.WRITE);
    }

    @Test
    @DisplayName("takes the name of the port method when its adapter shows nothing")
    void shouldTakeTheNameOfThePortMethod() {
        assertThat(kind(model(false, call(PORT, "findAll")), rims())).isEqualTo(AccessKind.READ);
        assertThat(kind(model(false, call(PORT, "findAll"), call(PORT, "store")), rims())).isEqualTo(AccessKind.WRITE);
    }

    @Test
    @DisplayName("reads with a GET of another system and writes with a POST")
    void shouldTakeTheHttpMethodOfCalls() {
        final Endpoint external = new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "PaymentApi", null, AccessKind.UNKNOWN);
        final ArchitectureModel model = model(false, call(PORT, "process"));

        assertThat(kind(model, rims(new RimFacts.PortStep(PORT, "process", ADAPTER, List.of(), List.of(external),
            AccessKind.READ)))).isEqualTo(AccessKind.READ);
        assertThat(kind(model, rims(new RimFacts.PortStep(PORT, "process", ADAPTER, List.of(), List.of(external),
            AccessKind.WRITE)))).isEqualTo(AccessKind.WRITE);
    }

    @Test
    @DisplayName("writes when it sends a message, whatever the name of the port method says")
    void shouldWriteWhenSending() {
        final Endpoint channel = new Endpoint(EndpointKind.CHANNEL, "orders", "kafka", AccessKind.READ);

        assertThat(kind(model(false, call(PORT, "find")), rims(step("find", channel)))).isEqualTo(AccessKind.WRITE);
    }

    @Test
    @DisplayName("takes the access set in the configuration before the name of the port method")
    void shouldTakeTheSetAccess() {
        final Endpoint set = new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.READ, true);

        assertThat(kind(model(false, call(PORT, "syncAll")), rims(step("syncAll", set)))).isEqualTo(AccessKind.READ);
    }

    @Test
    @DisplayName("keeps a use case taking a query reading and names the contradiction of a writing access")
    void shouldReportAQueryThatWrites() {
        final UseCaseViewService.Result result = new UseCaseViewService().viewsAndKinds(model(true,
            call(PORT, "save")), rims(step("save", table(AccessKind.WRITE))), List.of(), UseCaseViewSettings.defaults());

        assertThat(result.kinds().reading()).containsEntry(LOOKUP, true);
        assertThat(result.kinds().conflicts()).containsExactly(LOOKUP);
        assertThat(result.views()).filteredOn(view -> view.entry().type().equals(LOOKUP)).singleElement()
            .extracting(UseCaseView::kind).isEqualTo(AccessKind.READ);
    }

    @Test
    @DisplayName("counts the accesses of a use case it calls")
    void shouldCountTheAccessesOfACalledUseCase() {
        final ArchitectureModel model = model(false, call(INNER, "execute"));

        assertThat(kind(model, rims(step("find", table(AccessKind.READ))))).isEqualTo(AccessKind.READ);
    }

    @Test
    @DisplayName("lets the sequence diagrams choose by the decided kinds")
    void shouldLetSequencesChooseByTheKinds() {
        final ArchitectureModel model = model(false, call(PORT, "find"));
        final UseCaseKinds kinds = new UseCaseViewService().viewsAndKinds(model,
            rims(step("find", table(AccessKind.READ))), List.of(), UseCaseViewSettings.defaults()).kinds();

        assertThat(new SequenceEntries(model).useCases(false)).contains(LOOKUP);
        assertThat(new SequenceEntries(model, kinds.reading()).useCases(false)).doesNotContain(LOOKUP);
        assertThat(new SequenceEntries(model, kinds.reading()).useCases(true)).contains(LOOKUP);
    }

    @Test
    @DisplayName("tells the access of port methods, HTTP methods and combinations")
    void shouldTellAccesses() {
        assertThat(UseCaseKinds.ofPortMethod("findById")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseKinds.ofPortMethod("exists")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseKinds.ofPortMethod("isActive")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseKinds.ofPortMethod("issue")).isEqualTo(AccessKind.UNKNOWN);
        assertThat(UseCaseKinds.ofPortMethod("createQuery")).isEqualTo(AccessKind.UNKNOWN);
        assertThat(UseCaseKinds.ofPortMethod("saveAll")).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseKinds.ofHttpMethod("get")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseKinds.ofHttpMethod("DELETE")).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseKinds.ofHttpMethod("ANY")).isEqualTo(AccessKind.UNKNOWN);
        assertThat(UseCaseKinds.ofHttpMethod(null)).isEqualTo(AccessKind.UNKNOWN);
        assertThat(UseCaseKinds.stronger(AccessKind.READ, AccessKind.UNKNOWN)).isEqualTo(AccessKind.READ);
        assertThat(UseCaseKinds.stronger(AccessKind.READ, AccessKind.WRITE)).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseKinds.stronger(AccessKind.UNKNOWN, AccessKind.UNKNOWN)).isEqualTo(AccessKind.UNKNOWN);
        assertThat(UseCaseKinds.none().reading()).isEmpty();
        assertThat(new UseCaseKinds(Map.of(LOOKUP, true), List.of()).reading()).containsEntry(LOOKUP, true);
    }

    private static AccessKind kind(final ArchitectureModel model, final RimFacts rims) {
        final UseCaseViewService.Result result = new UseCaseViewService().viewsAndKinds(model, rims, List.of(),
            UseCaseViewSettings.defaults());
        return result.kinds().reading().get(LOOKUP) ? AccessKind.READ : AccessKind.WRITE;
    }

    private static Endpoint table(final AccessKind access) {
        return new Endpoint(EndpointKind.TABLE, "orders", null, access);
    }

    private static RimFacts.PortStep step(final String method, final Endpoint endpoint) {
        return new RimFacts.PortStep(PORT, method, ADAPTER, List.of(), List.of(endpoint));
    }

    private static RimFacts rims(final RimFacts.PortStep... steps) {
        return new RimFacts(List.of(), Arrays.asList(steps), List.of());
    }

    private static CallSite call(final TypeRef owner, final String method) {
        return new CallSite(owner, method);
    }

    /**
     * A use case {@code execute(String)} or {@code execute(LookupQuery)} whose handler makes the calls, a use case
     * the handler may call that finds through the port, and the port.
     */
    private static ArchitectureModel model(final boolean query, final CallSite... calls) {
        final TypeRef parameter = query ? QUERY : TypeRef.of("java.lang.String");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(LOOKUP, new TypeInfo(LOOKUP, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of(parameter))), null, null, null));
        types.put(LOOKUP_HANDLER, new TypeInfo(LOOKUP_HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(LOOKUP)), null,
            null, List.of(method("execute", List.of(parameter), calls)), null, null, null));
        types.put(INNER, new TypeInfo(INNER, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of(TypeRef.of("java.lang.String")))), null, null, null));
        types.put(INNER_HANDLER, new TypeInfo(INNER_HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(INNER)), null, null,
            List.of(method("execute", List.of(TypeRef.of("java.lang.String")), call(PORT, "find"))), null, null,
            null));
        types.put(QUERY, TypeInfo.of(QUERY, TypeKind.RECORD));
        types.put(PORT, TypeInfo.of(PORT, TypeKind.INTERFACE));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(LOOKUP, ddd(LOOKUP, Role.PRIMARY_PORT, null));
        roles.put(LOOKUP_HANDLER, ddd(LOOKUP_HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(INNER, ddd(INNER, Role.PRIMARY_PORT, null));
        roles.put(INNER_HANDLER, ddd(INNER_HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(QUERY, ddd(QUERY, Role.DOMAIN_COMMAND,
            new RoleDetails(null, null, null, null, null, true, null, null, null, null)));
        roles.put(PORT, ddd(PORT, Role.REPOSITORY, null));
        return new ArchitectureModel(types, roles, null, null, new Scope(List.of(PackagePattern.relativeTo(
            "com.example.shop", "com.example.shop..")), List.of(), Set.of()));
    }

    private static MethodInfo method(final String name, final List<TypeRef> parameters, final CallSite... calls) {
        return new MethodInfo(name, parameters, TypeRef.of("void"), List.of(calls), null, true);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, YAML), List.of()), null);
    }
}
