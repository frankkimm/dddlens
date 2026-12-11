package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureOrder;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureOrderId;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureRepository;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.EnhancementPlan;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import io.domainlifecycles.domain.types.AggregateRoot;
import io.domainlifecycles.domain.types.Entity;
import io.domainlifecycles.domain.types.Identity;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EnhancementAdapter")
class EnhancementAdapterTest {

    private static final RoleSource YAML = RoleSource.of(RoleSourceKind.YAML_CLASS, "test");

    @TempDir
    private Path output;

    @Test
    @DisplayName("weaves markers with type arguments and the identity annotation into copies only")
    void shouldWeaveCopies() throws Exception {
        final Path classes = Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        final byte[] original = Files.readAllBytes(classes.resolve(path(FixtureOrder.class)));
        final AnalysisInput input = new AnalysisInput(List.of(classes), List.of());
        final var inventory = new ClassFileInventoryAdapter().read(input);
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(ref(FixtureOrder.class), ddd(FixtureOrder.class, Role.AGGREGATE_ROOT,
            RoleDetails.none().withIdentityField("id")));
        roles.put(ref(FixtureOrderId.class), ddd(FixtureOrderId.class, Role.IDENTITY, RoleDetails.none()));
        roles.put(ref(FixtureRepository.class), ddd(FixtureRepository.class, Role.REPOSITORY,
            RoleDetails.none().withAggregate(ref(FixtureOrder.class))));
        final var model = new ArchitectureModel(inventory.types(), roles, null, null, null);
        final Path enhanced = output.resolve("enhanced-classes");

        new EnhancementAdapter().enhance(EnhancementPlan.of(model), model, new RenderingEnvironment(
            new DddlensConfiguration(1, "", null, null, null, null, null, null, null, null), input, enhanced));

        assertThat(Files.readAllBytes(classes.resolve(path(FixtureOrder.class)))).isEqualTo(original);
        try (URLClassLoader loader = new URLClassLoader(new URL[] {enhanced.toUri().toURL(), classes.toUri().toURL()},
            getClass().getClassLoader().getParent())) {
            final Class<?> order = Class.forName(FixtureOrder.class.getName(), false, childFirst(loader, enhanced));
            assertThat(typeArgument(order, AggregateRoot.class)).isEqualTo(FixtureOrderId.class.getName());
            assertThat(order.getDeclaredField("id").getAnnotation(Entity.Id.class)).isNotNull();
            final Class<?> identity = Class.forName(FixtureOrderId.class.getName(), false,
                childFirst(loader, enhanced));
            assertThat(typeArgument(identity, Identity.class)).isEqualTo(String.class.getName());
        }
    }

    private static ClassLoader childFirst(final URLClassLoader loader, final Path enhanced) throws Exception {
        return new URLClassLoader(new URL[] {enhanced.toUri().toURL()}, EnhancementAdapterTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded == null && name.startsWith(FixtureOrder.class.getPackageName())) {
                        try {
                            loaded = findClass(name);
                        } catch (final ClassNotFoundException e) {
                            loaded = null;
                        }
                    }
                    return loaded != null ? loaded : super.loadClass(name, resolve);
                }
            }
        };
    }

    private static String typeArgument(final Class<?> type, final Class<?> marker) {
        final Type generic = Arrays.stream(type.getGenericInterfaces())
            .filter(candidate -> candidate instanceof ParameterizedType parameterized
                && parameterized.getRawType().equals(marker))
            .findFirst().orElseThrow();
        return ((ParameterizedType) generic).getActualTypeArguments()[0].getTypeName();
    }

    private static ResolvedRoles ddd(final Class<?> type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(ref(type), role, details, YAML), List.of()),
            null);
    }

    private static TypeRef ref(final Class<?> type) {
        return TypeRef.of(type.getName());
    }

    private static String path(final Class<?> type) {
        return type.getName().replace('.', '/') + ".class";
    }
}
