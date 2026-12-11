package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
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
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.TableUse;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UseCaseViewsService")
class UseCaseViewsServiceTest {

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");
    private static final TypeRef VOID = TypeRef.of("void");
    private static final TypeRef BOOKING = TypeRef.of("com.example.application.BookingService");
    private static final TypeRef BOOKING_IMPL = TypeRef.of("com.example.application.DefaultBookingService");
    private static final TypeRef CARGO = TypeRef.of("com.example.domain.Cargo");
    private static final TypeRef CARGOS = TypeRef.of("com.example.domain.CargoRepository");
    private static final TypeRef JPA_CARGOS = TypeRef.of("com.example.infrastructure.JpaCargoRepository");
    private static final TypeRef ENTITY_MANAGER = TypeRef.of("jakarta.persistence.EntityManager");

    @Test
    @DisplayName("reaches the table of the aggregate through a repository implementation that is no configured "
        + "adapter, or the database without a known table")
    void shouldReachTablesThroughRepositoryImplementations() {
        final List<UseCaseView> withTable = views(List.of(new PersistenceEntity(CARGO, "Cargo", "cargo", true,
            List.of(), List.of())));
        assertThat(withTable).hasSize(1);
        assertThat(withTable.getFirst().endpoints())
            .containsExactly(new Endpoint(EndpointKind.TABLE, "cargo", null, AccessKind.WRITE, false, null,
                Set.of(TableUse.INSERTS)));

        assertThat(views(List.of()).getFirst().endpoints())
            .containsExactly(new Endpoint(EndpointKind.DATABASE, "jpa", null, AccessKind.WRITE));
    }

    @Test
    @DisplayName("reaches the table of the aggregate through a repository interface extending Spring Data")
    void shouldReachTablesThroughSpringDataInterfaces() {
        final TypeRef springData = TypeRef.of("com.example.infrastructure.CargoRepositoryJpa");
        final List<UseCaseView> views = views(List.of(new PersistenceEntity(CARGO, "Cargo", "cargo", true, List.of(),
            List.of())), new TypeInfo(springData, TypeKind.INTERFACE, new TreeSet<>(Set.of(CARGOS,
                TypeRef.of("org.springframework.data.repository.CrudRepository"))), null, null, List.of(), null,
                null));

        assertThat(views.getFirst().endpoints())
            .containsExactly(new Endpoint(EndpointKind.TABLE, "cargo", null, AccessKind.WRITE, false, null,
                Set.of(TableUse.INSERTS)));
    }

    private static List<UseCaseView> views(final List<PersistenceEntity> entities) {
        return views(entities, new TypeInfo(JPA_CARGOS, TypeKind.CLASS, new TreeSet<>(Set.of(CARGOS)), null, null,
            List.of(new MethodInfo("store", List.of(CARGO), VOID, List.of())), null, null));
    }

    private static List<UseCaseView> views(final List<PersistenceEntity> entities, final TypeInfo implementation) {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(BOOKING, new TypeInfo(BOOKING, TypeKind.INTERFACE, null, null, null, List.of(method("book")), null,
            null));
        types.put(BOOKING_IMPL, new TypeInfo(BOOKING_IMPL, TypeKind.CLASS, new TreeSet<>(Set.of(BOOKING)), null,
            null, List.of(new MethodInfo("book", List.of(), VOID, List.of(new CallSite(CARGO, "<init>"),
                new CallSite(CARGOS, "store")))), null, null));
        types.put(CARGO, TypeInfo.of(CARGO, TypeKind.CLASS));
        types.put(CARGOS, new TypeInfo(CARGOS, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo("store",
            List.of(CARGO), VOID, List.of())), null, null));
        types.put(implementation.type(), implementation);
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(BOOKING, new ResolvedRoles(role(BOOKING, Role.APPLICATION_SERVICE, RoleDetails.none()),
            role(BOOKING, Role.PRIMARY_PORT, RoleDetails.none())));
        roles.put(BOOKING_IMPL, new ResolvedRoles(role(BOOKING_IMPL, Role.APPLICATION_SERVICE, RoleDetails.none()),
            null));
        roles.put(CARGO, new ResolvedRoles(role(CARGO, Role.AGGREGATE_ROOT, RoleDetails.none()), null));
        roles.put(CARGOS, new ResolvedRoles(role(CARGOS, Role.REPOSITORY, new RoleDetails(null, null, null, CARGO,
            null, false, null, null, null, null)), null));
        final AdapterModel adapters = new AdapterModel(new TreeSet<>(), List.of(), List.of(), List.of(), entities,
            List.of(), List.of());
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, new Scope(List.of(
            PackagePattern.relativeTo("", "com.example..")), List.of(), Set.of())).withAdapters(adapters);
        final RenderingEnvironment environment = RenderingFixture.environment(false, false);
        return new UseCaseViewsService(ignored -> new EntityManagerCode(), de.kimmlingen.dddlens.domain.module.TechnologyHints.builder()
            .persistenceLibrary("jakarta.persistence.", "jpa").persistenceLibrary("javax.persistence.", "jpa")
            .persistenceLibrary("org.hibernate.", "hibernate").persistenceLibrary("org.springframework.data.", "spring-data")
            .persistenceLibrary("org.springframework.jdbc.", "jdbc").persistenceLibrary("java.sql.", "jdbc").build()).views(model, environment);
    }

    private static MethodInfo method(final String name) {
        return new MethodInfo(name, List.of(), VOID, List.of());
    }

    private static ResolvedRole role(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRole(new RoleAssignment(type, role, details, SOURCE), null);
    }

    /**
     * Code of the repository implementation: its method store calls the entity manager.
     */
    private static final class EntityManagerCode implements AdapterCode {

        @Override
        public List<TypeRef> adapters(final TypeRef port) {
            return List.of();
        }

        @Override
        public List<Step> steps(final TypeRef adapter, final String method, final int parameterCount) {
            return List.of();
        }

        @Override
        public List<Call> calls(final TypeRef type, final String method, final int parameterCount) {
            return type.equals(JPA_CARGOS) && "store".equals(method) ? List.of(new Call(ENTITY_MANAGER, "persist"))
                : List.of();
        }

        @Override
        public void close() {
            // nothing to release
        }
    }
}
